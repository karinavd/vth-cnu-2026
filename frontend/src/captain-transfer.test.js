import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';

let app;

function mountRosterUI() {
    document.body.innerHTML = `
        <div id="auth-box"></div>
        <div id="roster-header"></div>
        <div id="agents-grid"></div>
        <div id="hateoas-actions"></div>
    `;
}

function rosterResponse() {
    return {
        id: 'r-202', captainId: 'p-001', mapName: 'Ascent', status: 'DRAFT',
        members: [
            { slot: 1, playerId: 'p-001', playerTag: 'Captain#UA', agentKey: 'sova', roleType: 'CAPTAIN' },
            { slot: 2, playerId: 'p-002', playerTag: 'Teammate#UA', agentKey: 'sage', roleType: 'PLAYER' }
        ],
        _links: {
            self: { href: 'https://roster.example/custom/roster-202', method: 'GET' },
            transfer_captain: { href: 'https://roster.example/actions/change-captain', method: 'PUT' },
            lock_in: { href: '/custom/lock', method: 'POST' }
        }
    };
}

function transferredRoster(roster) {
    return {
        ...roster,
        captainId: 'p-002',
        members: roster.members.map(member => ({
            ...member,
            roleType: member.playerId === 'p-002' ? 'CAPTAIN' : 'PLAYER'
        })),
        _links: { self: roster._links.self }
    };
}

function submitTransfer(playerId = 'p-002') {
    const form = document.getElementById('transfer-captain-form');
    form.elements.newCaptainId.value = playerId;
    return form.onsubmit(new Event('submit', { cancelable: true }));
}

describe('Captain transfer: HAL action and refreshed permissions', () => {
    beforeAll(async () => {
        vi.stubEnv('VITE_ROSTER_SERVICE_URL', 'http://localhost:8080');
        app = await import('./main.js');
    });

    beforeEach(() => {
        mountRosterUI();
        localStorage.setItem('jwt_token', 'jwt-token-for-Captain#UA');
        vi.stubGlobal('fetch', vi.fn());
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        vi.unstubAllEnvs();
        localStorage.clear();
    });

    it('offers transfer only when the server publishes transfer_captain', () => {
        const roster = rosterResponse();
        app.renderRosterUI(roster);
        expect(document.getElementById('transfer-captain-form')).not.toBeNull();
        expect([...document.getElementById('new-captain-id').options].map(option => option.value))
            .toEqual(['', 'p-002']);

        delete roster._links.transfer_captain;
        app.renderRosterUI(roster);
        expect(document.getElementById('transfer-captain-form')).toBeNull();
        expect(fetch).not.toHaveBeenCalled();
    });

    it('follows HAL href and method, then re-GETs roles and actions after an empty 200 OK', async () => {
        const roster = rosterResponse();
        fetch.mockResolvedValueOnce(new Response(null, { status: 200 }))
            .mockResolvedValueOnce(Response.json(transferredRoster(roster)));
        app.renderRosterUI(roster);

        await submitTransfer();

        expect(fetch).toHaveBeenNthCalledWith(1, roster._links.transfer_captain.href, {
            method: 'PUT',
            headers: {
                'Content-Type': 'application/json',
                'X-Player-Id': 'p-001',
                'Authorization': 'Bearer jwt-token-for-Captain#UA'
            },
            body: JSON.stringify({ newCaptainId: 'p-002' })
        });
        expect(fetch).toHaveBeenNthCalledWith(2, roster._links.self.href, {
            method: 'GET',
            headers: {
                'X-Player-Id': 'p-001',
                'Authorization': 'Bearer jwt-token-for-Captain#UA'
            }
        });
        expect(fetch).toHaveBeenCalledTimes(2);
        expect(document.getElementById('agents-grid').children[0].textContent).not.toContain('CAPTAIN');
        expect(document.getElementById('agents-grid').children[1].textContent).toContain('CAPTAIN');
        expect(document.getElementById('transfer-captain-form')).toBeNull();
        expect(document.getElementById('lock-btn')).toBeNull();
        expect(roster.captainId).toBe('p-001');
    });

    it('resolves service-relative HAL links for both transfer and re-GET', async () => {
        const roster = rosterResponse();
        roster._links.transfer_captain.href = '/custom/transfer';
        roster._links.self.href = '/custom/roster';
        fetch.mockResolvedValueOnce(new Response(null, { status: 200 }))
            .mockResolvedValueOnce(Response.json(transferredRoster(roster)));
        app.renderRosterUI(roster);

        await submitTransfer();

        expect(fetch.mock.calls.map(([url]) => url)).toEqual([
            'http://localhost:8080/custom/transfer',
            'http://localhost:8080/custom/roster'
        ]);
    });

    it('waits for re-GET and prevents duplicate submissions while the transfer is pending', async () => {
        const roster = rosterResponse();
        let finishTransfer;
        let finishReload;
        fetch.mockReturnValueOnce(new Promise(resolve => { finishTransfer = resolve; }))
            .mockReturnValueOnce(new Promise(resolve => { finishReload = resolve; }));
        app.renderRosterUI(roster);

        const pending = submitTransfer();
        expect(document.getElementById('transfer-captain-btn').disabled).toBe(true);
        expect(document.getElementById('new-captain-id').disabled).toBe(true);
        await submitTransfer();
        expect(fetch).toHaveBeenCalledTimes(1);

        finishTransfer(new Response(null, { status: 200 }));
        await vi.waitFor(() => expect(fetch).toHaveBeenCalledTimes(2));
        expect(document.getElementById('transfer-captain-btn').disabled).toBe(true);
        expect(document.getElementById('agents-grid').children[0].textContent).toContain('CAPTAIN');

        finishReload(Response.json(transferredRoster(roster)));
        await pending;
        expect(document.getElementById('transfer-captain-form')).toBeNull();
    });

    it.each([
        [400, { code: 'SELF_CAPTAIN_TRANSFER', message: 'Choose another player' }, 'Choose another player'],
        [403, { code: 'FORBIDDEN_NOT_CAPTAIN', message: 'Only the captain can transfer' }, 'Only the captain can transfer'],
        [409, { _embedded: { errors: [{ message: 'Roster changed, try again' }] } }, 'Roster changed, try again']
    ])('shows HTTP %i without changing roles or reloading the roster', async (status, body, message) => {
        const roster = rosterResponse();
        fetch.mockResolvedValueOnce(Response.json(body, { status }));
        app.renderRosterUI(roster);

        await submitTransfer();

        const errorBox = document.getElementById('transfer-captain-error');
        expect(errorBox.hidden).toBe(false);
        expect(errorBox.textContent).toContain(`HTTP ${status}`);
        expect(errorBox.textContent).toContain(message);
        expect(fetch).toHaveBeenCalledTimes(1);
        expect(roster.captainId).toBe('p-001');
        expect(document.getElementById('agents-grid').children[0].textContent).toContain('CAPTAIN');
        expect(document.getElementById('transfer-captain-btn').disabled).toBe(false);
        expect(document.getElementById('new-captain-id').disabled).toBe(false);
    });

    it.each(['', '<b>Conflict</b>'])('handles a non-JSON API error safely: %j', async body => {
        fetch.mockResolvedValueOnce(new Response(body, { status: 409, statusText: 'Conflict' }));
        app.renderRosterUI(rosterResponse());

        await submitTransfer();

        const errorBox = document.getElementById('transfer-captain-error');
        expect(errorBox.textContent).toContain('HTTP 409');
        expect(errorBox.textContent).toContain(body || 'Conflict');
        expect(errorBox.querySelector('b')).toBeNull();
        expect(fetch).toHaveBeenCalledTimes(1);
    });

    it('shows network errors and allows retrying the same action', async () => {
        const roster = rosterResponse();
        fetch.mockRejectedValueOnce(new Error('Network unavailable'))
            .mockResolvedValueOnce(new Response(null, { status: 200 }))
            .mockResolvedValueOnce(Response.json(transferredRoster(roster)));
        app.renderRosterUI(roster);

        await submitTransfer();
        expect(document.getElementById('transfer-captain-error').textContent).toContain('Network unavailable');
        expect(document.getElementById('transfer-captain-btn').disabled).toBe(false);

        await submitTransfer();
        expect(fetch).toHaveBeenCalledTimes(3);
        expect(document.getElementById('transfer-captain-form')).toBeNull();
    });

    it('sends no request until another roster member is selected', async () => {
        app.renderRosterUI(rosterResponse());
        await submitTransfer('');
        expect(fetch).not.toHaveBeenCalled();

        const roster = rosterResponse();
        roster.members = [roster.members[0]];
        app.renderRosterUI(roster);
        expect(document.getElementById('transfer-captain-btn').disabled).toBe(true);
        await submitTransfer();
        expect(fetch).not.toHaveBeenCalled();
    });

    it('keeps transferred roles and permissions when mock mode reloads the roster', async () => {
        vi.stubEnv('VITE_ROSTER_SERVICE_URL', 'mock');
        vi.resetModules();
        document.body.innerHTML = '';
        const mockApp = await import('./main.js');
        mountRosterUI();
        await mockApp.loadRoster();
        await window.selectAgentFromCatalog('sova');
        await window.selectAgentFromCatalog('sage');

        await submitTransfer();
        await mockApp.loadRoster();

        expect(document.getElementById('agents-grid').children[1].textContent).toContain('CAPTAIN');
        expect(document.getElementById('transfer-captain-form')).toBeNull();
        expect(document.getElementById('lock-btn')).toBeNull();
        expect(fetch).not.toHaveBeenCalled();
    });
});
