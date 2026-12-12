# Valorant Tactical Hub — Monorepo Automation Makefile
GRADLE_VERSION := 9.9.1

# Local Gradle targets use the wrapper and shell appropriate for the host OS.
ifeq ($(OS),Windows_NT)
GRADLEW := gradlew.bat
DEV_ENV := set "VTH_ENVIRONMENT=dev" &&
init test build run-roster run-analytics run-rank: SHELL := cmd.exe
init test build run-roster run-analytics run-rank: .SHELLFLAGS := /c
else
GRADLEW := ./gradlew
DEV_ENV := VTH_ENVIRONMENT=dev
endif

.PHONY: setup-gradle init up-db down-db test build build-docker run-roster run-analytics run-rank dev-frontend dev-mock dev-api deploy-cloud deploy-frontend

# --- Підготовка проєкту та залежностей ---
setup-gradle:
	gradle wrapper --gradle-version $(GRADLE_VERSION) --distribution-type bin
ifneq ($(OS),Windows_NT)
	chmod +x gradlew
endif

init:
	$(GRADLEW) classes testClasses
	npm --prefix frontend install
	npm --prefix open-api install

# --- Локальна розробка (Завдання після Лекції 2) ---
up-db:
	docker compose up -d

down-db:
	docker compose down

test:
	$(GRADLEW) test
	npm --prefix frontend run test

build:
	$(GRADLEW) clean build
	npm --prefix frontend run test

run-roster:
	$(DEV_ENV) $(GRADLEW) :roster-service:run

run-analytics:
	$(DEV_ENV) $(GRADLEW) :match-analytics-service:run

run-rank:
	$(DEV_ENV) $(GRADLEW) :rank-calculator-service:run

dev-frontend:
	npm --prefix frontend run dev

dev-mock:
	npm --prefix frontend run dev:mock

dev-api:
	npm --prefix open-api run dev

# --- Збірка Docker-образів та деплой у Google Cloud Run + Neon ---
build-docker:
	@test -f .env.cloud || (echo "Помилка: створіть .env.cloud на основі .env.cloud.example" && exit 1)
	@set -a && . ./.env.cloud && set +a && ./gradlew jib

deploy-cloud: build-docker
	@set -a && . ./.env.cloud && set +a && \
	echo "1/3 Деплой rank-calculator-service у Cloud Run..." && \
	gcloud run deploy rank-calculator-service \
		--image $$GCP_REGION-docker.pkg.dev/$$GCP_PROJECT_ID/valorant-repo/rank-calculator-service:latest \
		--region $$GCP_REGION --platform managed --allow-unauthenticated \
		--set-env-vars="VTH_ENVIRONMENT=cloud" && \
	RANK_URL=$$(gcloud run services describe rank-calculator-service --region $$GCP_REGION --format='value(status.url)') && \
	echo "2/3 Деплой roster-service у Cloud Run (Neon roster_db)..." && \
	gcloud run deploy roster-service \
		--image $$GCP_REGION-docker.pkg.dev/$$GCP_PROJECT_ID/valorant-repo/roster-service:latest \
		--region $$GCP_REGION --platform managed --allow-unauthenticated \
		--set-env-vars="VTH_ENVIRONMENT=cloud,JDBC_DATABASE_URL=$$NEON_ROSTER_JDBC_URL,DB_USER=$$NEON_DB_USER,DB_PASSWORD=$$NEON_DB_PASSWORD" && \
	ROSTER_URL=$$(gcloud run services describe roster-service --region $$GCP_REGION --format='value(status.url)') && \
	echo "3/3 Деплой match-analytics-service у Cloud Run (Neon analytics_db)..." && \
	gcloud run deploy match-analytics-service \
		--image $$GCP_REGION-docker.pkg.dev/$$GCP_PROJECT_ID/valorant-repo/match-analytics-service:latest \
		--region $$GCP_REGION --platform managed --allow-unauthenticated \
		--set-env-vars="VTH_ENVIRONMENT=cloud,JDBC_DATABASE_URL=$$NEON_ANALYTICS_JDBC_URL,DB_USER=$$NEON_DB_USER,DB_PASSWORD=$$NEON_DB_PASSWORD,RANK_CALCULATOR_URL=$$RANK_URL,ROSTER_SERVICE_URL=$$ROSTER_URL" && \
	ANALYTICS_URL=$$(gcloud run services describe match-analytics-service --region $$GCP_REGION --format='value(status.url)') && \
	echo "Готово! URL сервісів для frontend/.env.cloud:" && \
	echo "VITE_ROSTER_SERVICE_URL=$$ROSTER_URL" && \
	echo "VITE_ANALYTICS_SERVICE_URL=$$ANALYTICS_URL" && \
	echo "VITE_RANK_CALCULATOR_SERVICE_URL=$$RANK_URL"

deploy-frontend:
	npm --prefix frontend run deploy
