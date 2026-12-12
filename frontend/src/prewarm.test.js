import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

let prewarmCloudServices;

describe('Service health warm-up', () => {
    beforeEach(async () => {
        vi.resetModules();
        document.body.innerHTML = '';
        vi.stubEnv('VITE_ROSTER_SERVICE_URL', 'https://roster.example/');
        vi.stubEnv('VITE_ANALYTICS_SERVICE_URL', 'https://analytics.example');
        vi.stubEnv('VITE_RANK_CALCULATOR_SERVICE_URL', 'https://rank.example');
        vi.stubGlobal('fetch', vi.fn());
        ({ prewarmCloudServices } = await import('./main.js'));
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.unstubAllGlobals();
        vi.unstubAllEnvs();
    });

    it('warms all three services through the public canonical health endpoint', async () => {
        fetch.mockResolvedValue(new Response(null, { status: 200 }));

        const results = await prewarmCloudServices();

        expect(fetch.mock.calls.map(([url]) => url)).toEqual([
            'https://roster.example/api/v1/health',
            'https://analytics.example/api/v1/health',
            'https://rank.example/api/v1/health'
        ]);
        for (const [, options] of fetch.mock.calls) {
            expect(options).toEqual({ signal: expect.any(AbortSignal) });
        }
        expect(results.map(result => result.status)).toEqual(['fulfilled', 'fulfilled', 'fulfilled']);
    });

    it('handles HTTP and network failures independently without rejecting the whole warm-up', async () => {
        fetch.mockResolvedValueOnce(new Response(null, { status: 200 }))
            .mockResolvedValueOnce(new Response(null, { status: 503 }))
            .mockRejectedValueOnce(new Error('Service offline'));

        const results = await prewarmCloudServices();

        expect(fetch).toHaveBeenCalledTimes(3);
        expect(results.map(result => result.status)).toEqual(['fulfilled', 'rejected', 'rejected']);
        expect(results[1].reason.message).toContain('HTTP 503');
    });

    it('skips mock and unconfigured services', async () => {
        vi.stubEnv('VITE_ROSTER_SERVICE_URL', 'mock');
        vi.stubEnv('VITE_ANALYTICS_SERVICE_URL', 'mock');
        vi.stubEnv('VITE_RANK_CALCULATOR_SERVICE_URL', '');
        vi.resetModules();
        ({ prewarmCloudServices } = await import('./main.js'));

        expect(await prewarmCloudServices()).toEqual([]);
        expect(fetch).not.toHaveBeenCalled();
    });

    it('aborts slow requests after 30 seconds', async () => {
        vi.useFakeTimers();
        fetch.mockImplementation((url, { signal }) => new Promise((resolve, reject) => {
            signal.addEventListener('abort', () => reject(new Error('Request timed out')), { once: true });
        }));

        const pending = prewarmCloudServices();
        await vi.advanceTimersByTimeAsync(30000);
        const results = await pending;

        expect(results.map(result => result.status)).toEqual(['rejected', 'rejected', 'rejected']);
        expect(vi.getTimerCount()).toBe(0);
    });
});
