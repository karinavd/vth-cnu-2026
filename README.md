# Valorant Tactical Hub — Starter Kit

Навчальний мікросервісний монорепозиторій (`ua.cdu.edu.fotius.fspm.valorant`).

**Технологічний стек:** Java 25, Gradle 9.9.1, Micronaut 5.0.2 (`jakarta.inject`), Jib 3.5.2, PostgreSQL 18, Flyway, JDBI 3, Testcontainers, Vite + TailwindCSS.

## Архітектура та Модулі

1. **`roster-service`** (Port 8080): Контекст *Tactical Draft*. Машина станів (`DRAFT` -> `LOCKED` -> `ARCHIVED`), HATEOAS HAL (`_links`), рольова модель (`CAPTAIN` / `PLAYER`).
2. **`match-analytics-service`** (Port 8081): Контекст *Match History*. Валідація результату матчу, міжсервісний REST-виклик в `rank-calculator-service`, перехід стану `roster-service` в `ARCHIVED` після фіксації гри.
3. **`rank-calculator-service`** (Port 8082): *Stateless Pure Domain Service*. Обчислення дельти рейтингу (RR), перформанс-бонуси, штрафи, просування по рангу (TDD).
4. **`frontend`**: Tactical HUD Console на Vite, Vanilla JS та TailwindCSS. Dynamic UI керується наявністю `_links`. Реалізує **Fault Tolerance & Offline-First Seed** (миттєвий рендер пріоритетного пулу мета-агентів із committed seed, фонова гідрація з Riot Games API та локальне кешування).

---

## Початок роботи з GitHub та елементи GitOps (GitHub Actions CI)

Робота над лабораторними виконується у вашому **власному форку** репозиторію (без створення Pull Request у оригінальний репозиторій викладача):

1. Натисніть кнопку **Fork** у правому верхньому куті цього репозиторію на GitHub та створіть форк у власному акаунті.
2. Склонуйте **свій** форк локально:
   ```bash
   git clone https://github.com/<ВАШ_ЛОГІН>/vth-cnu-2026.git
   cd valorant-tactical-hub
   ```
3. *(Необовʼязково)* Додайте оригінальний репозиторій викладача як `upstream`, щоб за потреби підтягувати оновлення:
   ```bash
   git remote add upstream https://github.com/pnedonosko/vth-cnu-2026.git
   ```
4. *(Необовʼязково)* Увімкніть GitHub Actions CI у своєму форку:
   * Відкрийте вкладку **Actions** у вашому форку на GitHub та натисніть зелену кнопку *«I understand my workflows, go ahead and enable them»*.
   * Тепер при кожному `git push` GitHub автоматично компілюватиме всі три сервіси, запускатиме Unit + Testcontainers тести та перевірятиме збірку фронтенду.
5. **Безпека секретів:** ніколи не комітьте файл `.env.cloud` із паролями від Neon PostgreSQL (він уже доданий у `.gitignore`).

---

## Архітектурна структура та навчальні завдання

1. **`roster-service` (Зразок Pragmatic DDD + Light Hexagonal):**
   * `domain/` — Aggregate Root `Roster`, Value Objects (`AgentPick`, `RosterId`, `PlayerId`, `AgentKey`), порт до БД `RosterRepository`.
   * `application/` — `RosterApplicationService` (оркестрація Use Cases через `jakarta.inject`).
   * `infrastructure/` — `JdbiRosterRepository` (JDBI 3 + HikariCP) та `RosterController` (REST, HAL `_links`, Micronaut Validation).
2. **`match-analytics-service` (Лабораторна робота №1 — Рефакторинг у DDD):**
   * Навмисно реалізований у стилі *Transaction Script* (SQL через JDBI 3 прямо в `MatchController`).
   * **Завдання:** винести бізнес-логіку та інваріанти в доменну модель, виділити порт репозиторію та `MatchApplicationService` за зразком `roster-service`.
3. **`rank-calculator-service` (Лабораторна робота №2 — Перехід на DI):**
   * Використовує `@FunctionalInterface RatingPolicy` зі статичним методом `defaultCompetitivePolicy`.
   * **Завдання:** перевести розрахунок рейтингу на інжектовані `@Singleton` біни через `jakarta.inject` з конфігурованими коефіцієнтами.

**Увага**: для спрощення ми використовуємо фіксоване призначення слотів в ростері до гравців в БД, тобто слот 1 призначається жорстко гравцю з `playerId="p-001"`, а слот 2 для `playerId="p-001"` і тд.

---

## Швидка навігація по монорепозиторію (утиліти fd та rg)

Під час дослідження кодової бази та рефакторингу Match Analytics за зразком roster-service можна використати CLI-утиліти `fd` (пошук файлів і директорій) та `rg` (ripgrep - пошук по вмісту коду) замість ручного перегляду папок у IDE:

1. Пошук файлів, пакетів та модулів (`fd`):
   - Знайти всі директорії (пакети) в межах еталонного сервісу, щоб побачити його пошарову структуру:
      ```bash
      fd -t d . roster-service
      ```
   - Знайти всі Java-файли в конкретному мікросервісі:
      ```bash
      fd -e java . match-analytics-service 
      ```
   - Знайти всі файли контролерів у всьому монорепозиторії (ігноруючи регістр):
      ```bash
      fd -i controller
      ```
   - Знайти міграції бази даних або SQL-скрипти початкового заповнення (наприклад, V2__seed_data.sql):
      ```bash
      fd -e sql
      ```
   - Знайти конфігураційні файли сервісів (application.yml / .properties), де задані порти та URL сусідніх сервісів:
      ```bash
      fd "application\.(yml|yaml|properties)"
      ```
2. Пошук класів, методів та місць їх виклику (`rg`):
   - Знайти оголошення класів та інтерфейсів у пакеті сервісу (наприклад, у roster-service):
      ```bash
      rg "class |interface " roster-service
      ```
   - Знайти оголошення конкретного класу (наприклад, RosterApplicationService або обробника винятків):
      ```bash
      rg "class (RosterApplicationService|DomainExceptionHandler)"
      ```
   - Знайти всі публічні методи в сервісах додатку або контролерах (пошук лише по Java-файлах через -t java):
      ```bash
      rg -t java "public .*\(" match-analytics-service
      ```
   - Знайти всі місця, де викликається конкретний метод чи інтеграційний клієнт (наприклад, звернення до rankClient або rosterClient):
      ```bash
      rg -t java "(rankClient|rosterClient)\." match-analytics-service
      ```
   - Знайти ендпоінти REST API (анотації @Get, @Post, @Patch, @Controller) по всьому проєкту:
      ```bash
      rg -t java "@(Controller|Get|Post|Patch|Delete)"
      ```

---

## 1. Ініціалізація та локальний запуск (Після Лекції "Плануємо мікросервісний додаток")

1. **Ініціалізуйте залежності проєкту** (один раз після `git clone`):
   ```bash
   make init
   ```
2. **Запустіть ізольовані бази даних PostgreSQL:**
   ```bash
   make up-db
   ```
3. **Запустіть мікросервіси** (у трьох окремих терміналах):
   ```bash
   make run-roster      # http://localhost:8080
   make run-analytics   # http://localhost:8081
   make run-rank        # http://localhost:8082
   ```
4. **Запустіть Frontend SPA та Swagger UI:**
   ```bash
   make dev-frontend    # http://localhost:3000 (повний стек із бекендом)
   make dev-mock        # http://localhost:3000 (автономний режим без бекенду)
   make dev-api         # http://localhost:3001 (Swagger UI OpenAPI 3.1)
   ```
5. **Запуск тестів** (Unit + Testcontainers PostgreSQL 18):
   ```bash
   make test
   ```

### Команди перевірки REST-сервісів

Команди подано з авторизацією Капітана (`jwt-token-for-ProGamer#EUW`) та ID його користувача `p-001`. Інших можна знайти в коді (roseter-service -> V2__seed_data.sql).

1. Стан ростеру 
   ```bash
   curl -i -H "Authorization: Bearer jwt-token-for-ProGamer#EUW" http://localhost:8080/api/v1/rosters/r-101
   ```
2. Призначення агента в драфті ростера
   ```bash
   curl -i -X POST \
      -H "Authorization: Bearer jwt-token-for-ProGamer#EUW" \
      -H "Content-Type: application/json" \
      -H "X-Player-Id: p-001" \
      -d '{
         "slot": 3,
         "playerId": "p-003",
         "agentKey": "abs"
      }' \
      http://localhost:8080/api/v1/rosters/r-101/agents
   ```
   Де: 
      - slot (1..5) — номер слоту в команді (наприклад, 5 для тестування додавання 5-го чи 6-го агента в DRAFT або зміни вже зафіксованого складу LOCKED).
      - agentId — ідентифікатор агента з каталогу valorant-api.com (у прикладі вказано UUID агента Jett, оскільки в коді є валідація формату UUID агентів).
      - playerId — ідентифікатор гравця, який обирає цього агента.  
3. Видалення агента з ростеру
   ```bash
   curl -i -X DELETE \
      -H "Authorization: Bearer jwt-token-for-ProGamer#EUW" \
      -H "X-Player-Id: p-001" \
      http://localhost:8080/api/v1/rosters/r-101/agents/deadlock
   ```  
4. Запит аналітики (для гравця `playerId="p-001"`)
   ```bash
   curl -i http://localhost:8081/api/v1/matches/history/p-001
   ```    
5. Безпосереднє обчислення рангу в rank-calculator-service:
   ```bash
   curl -i -X POST \
      -H "Content-Type: application/json" \
      -d '{"isWin":true,"roundMargin":5,"kills":22,"deaths":12,"assists":5,"combatScore":310,"isAfk":false}' \
      http://localhost:8082/internal/v1/calculate-rating
   ```

---

### Перевірка доступності сервісів (health)

Усі три сервіси мають публічний `GET /api/v1/health`, який не потребує JWT.
Контракт описано в `open-api/openapi.yaml`: `200 OK` із `{"status":"UP"}`;
для roster та analytics при помилці підключення до БД — `503 Service Unavailable`
із `{"status":"DOWN"}`. Подробиці JDBC-помилки в HTTP-відповідь не потрапляють.

`HealthController` — HTTP-адаптер у шарі `infrastructure`. `@Controller` задає маршрут,
`@Get` обробляє GET-запит, а `@Serdeable HealthResponse` визначає JSON-відповідь.
У roster та analytics конструкторний `jakarta.inject.Inject` передає `Jdbi`.
Метод `health()` виконує `SELECT 1`: цей запит не змінює таблиць і підтверджує, що
PostgreSQL приймає SQL через справжнє з'єднання. `@ExecuteOn(TaskExecutors.BLOCKING)`
виносить блокуючу JDBC-операцію з HTTP event loop; ліміт SQL-запиту — 2 секунди
(отримання з'єднання окремо обмежується налаштуваннями HikariCP).
У stateless `rank-calculator-service` перевірки БД немає.
Це перевірка готовності інфраструктури; агрегати DDD та repository-порти не змінюються.

Для локальної перевірки запустіть БД через `make up-db`, а сервіси — командами
`make run-roster`, `make run-analytics`, `make run-rank` в окремих терміналах.
Після зміни Java-коду перезапустіть запущені сервіси. У PowerShell використовуйте
саме `curl.exe`, щоб уникнути однойменного псевдоніма:

```powershell
curl.exe -i http://localhost:8080/api/v1/health
curl.exe -i http://localhost:8081/api/v1/health
curl.exe -i http://localhost:8082/api/v1/health
```

У Git Bash / Linux / macOS ці самі запити можна виконувати через `curl -i`.
Успішна відповідь усіх трьох сервісів має статус `200` і тіло `{"status":"UP"}`.
Під час реалізації це підтверджено через `curl.exe` на портах 8080, 8081 та 8082;
для analytics також підтверджено `503 {"status":"DOWN"}` після зупинки його БД.
Для цієї ручної перевірки roster та analytics використано тимчасовий PostgreSQL
на окремому порту й UTC для JVM: стандартне локальне підключення до порту 5432
на машині перевірки відхилило пароль. Параметри наявних БД не змінювалися.
Якщо БД недоступна вже під час запуску, Flyway / DataSource можуть не дати застосунку
запуститися; відповідь `503` стосується помилки перевірки у вже запущеному сервісі.

`prewarmCloudServices()` у frontend паралельно викликає health для адрес із
`VITE_ROSTER_SERVICE_URL`, `VITE_ANALYTICS_SERVICE_URL` та
`VITE_RANK_CALCULATOR_SERVICE_URL`. Функція запускається при `DOMContentLoaded`,
не блокує вхід чи завантаження ростеру, пропускає mock / відсутні адреси та
завершує повільні запити після 30 секунд. `Promise.allSettled()` ізолює помилки
окремих сервісів. Для cloud-конфігурації є `frontend/.env.cloud.example`.

До цих змін у цій версії репозиторію не було ні health-контролерів, ні
`prewarmCloudServices()`, ні відповідного запису OpenAPI. `application-cloud.yml`
змінює пул підключень, але сам не створює HTTP-маршрути. Якщо health працює у
хмарному деплої, а локально — ні, потрібно порівняти версію розгорнутого коду,
точний шлях (`/api/v1/health`, а не `/health`) та переконатися, що локальний процес
перезапущено. Конкретний хмарний деплой у межах цього завдання не перевірявся.

`HealthControllerTest` у кожному сервісі перевіряє через HTTP відповідь `200`
без авторизації та точну JSON-структуру. У двох сервісах із БД також перевіряється
реакція контролера на невдале JDBC-з'єднання (`503` без внутрішніх деталей).
`frontend/src/prewarm.test.js` перевіряє три адреси, обробку помилок, mock-режим
і тайм-аут. Повна перевірка:

```bash
make test
```

## 2. Налаштування Хмари: Google Cloud Run + Neon PostgreSQL

Кожен студент розгортає власну копію системи у своєму Google Cloud проєкті та безкоштовному інстансі **Neon**.

### Крок А. Створення баз даних у Neon
1. Зареєструйтесь на [neon.tech](https://neon.tech) та створіть новий проєкт (**PostgreSQL 18**, регіон бажано обрати найближчий до вашого Cloud Run, наприклад `aws-us-east-1` для `us-central1`).
2. У вкладці **Databases** створіть дві окремі бази даних (дотримання *Database per Service*):
   * `roster_db`
   * `analytics_db`
3. На вкладці **Dashboard / Connection Details** скопіюйте **Direct connection** рядок (важливо: **вимкніть** галочку *Connection pooling* / приберіть `-pooler` з хоста, оскільки Flyway використовує `pg_advisory_lock`).

### Крок Б. Підготовка Google Cloud (`gcloud`)
1. Створіть проєкт у [Google Cloud Console](https://console.cloud.google.com) та авторизуйтесь у CLI:
   ```bash
   gcloud auth login
   gcloud config set project YOUR_PROJECT_ID
   ```
2. Увімкніть необхідні API (Cloud Run та Artifact Registry):
   ```bash
   gcloud services enable run.googleapis.com artifactregistry.googleapis.com
   ```
3. Створіть репозиторій для Docker-образів (один раз на проєкт):
   ```bash
   gcloud artifacts repositories create valorant-repo \
     --repository-format=docker \
     --location=us-central1
   gcloud auth configure-docker us-central1-docker.pkg.dev
   ```

### Крок В. Конфігурація та автоматичний деплой
1. Скопіюйте шаблон змінних оточення:
   ```bash
   cp .env.cloud.example .env.cloud
   ```
2. Впишіть у `.env.cloud` ваш `GCP_PROJECT_ID`, `NEON_ROSTER_JDBC_URL`, `NEON_ANALYTICS_JDBC_URL`, `NEON_DB_USER` та `NEON_DB_PASSWORD`.
3. Зберіть Docker-образи через Jib (`make build-docker`) або одразу виконайте повний деплой у Cloud Run однією командою:
   ```bash
   make deploy-cloud
   ```
   *Під час старту в хмарі сервіси активують профіль `VTH_ENVIRONMENT=cloud` (`application-cloud.yml`), де налаштований пул HikariCP під serverless cold-start Neon, а Flyway автоматично застосує SQL-міграції.*
4. Отримані в консолі URL-адреси впишіть у `frontend/.env.cloud` та задеплойте фронтенд у Firebase Hosting (`make deploy-frontend`).
