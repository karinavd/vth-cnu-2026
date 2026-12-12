# 1.1. UML Activity Diagram із доріжками для POST /matches/submit

Діаграма побудована за реалізацією Valorant Tactical Hub у цьому репозиторії. Повний шлях HTTP-запиту — `POST /api/v1/matches/submit`: префікс `/api/v1/matches` задає `@Controller`, а `/submit` додає `@Post` у `MatchController`.

Основна діаграма відображає поточний код. Окремий цільовий фрагмент показує перевірки JWT і відмову `403` з умови завдання, яких у цьому сценарії ще немає. Це дозволяє виконати моделювання вимоги й одночасно пояснити відмінності реалізації.

## Експортовані діаграми

[Відкрити основну діаграму в повному розмірі](01-matches-submit.png).

![Activity Diagram: п'ять доріжок, перевірки, REST-виклики, транзакція та компенсація](01-matches-submit.png)

[Відкрити цільовий фрагмент JWT / 403](01-matches-submit-auth-target.png).

![Цільова перевірка JWT та дозволу на submit з відповідями 401 і 403](01-matches-submit-auth-target.png)

Редаговані джерела: [основний PlantUML](01-matches-submit.puml) і [цільовий фрагмент PlantUML](01-matches-submit-auth-target.puml). PNG лежать у тій самій директорії, що й цей Markdown-файл.

## Як читати діаграму

Доріжка відповідає за компонент, який виконує дію. Заокруглений прямокутник — дія; ромб — перевірка; напис у квадратних дужках — guard condition, тобто умова вибору гілки. Чорна початкова точка позначає початок сценарію, кінцева — завершення конкретної гілки. Перехід між доріжками з позначкою REST показує HTTP-виклик або повернення керування після відповіді. SQL виконується в `analytics_db` через JDBI, а не через REST.

| Доріжка | Відповідальність |
| --- | --- |
| Frontend SPA (Client) | Зібрати статистику, перевірити форму, скористатися HAL-посиланням `submit_match`, показати відповідь і оновити ростер. |
| `match-analytics-service` | Перевірити заголовок, отримати ростер, перевірити його стан, викликати рейтинг і архівацію, зберегти матч та за потреби запустити компенсацію. |
| `roster-service` | Перевірити mock-токен, знайти агрегат `Roster` і виконати його переходи стану через application service та repository. |
| `rank-calculator-service` | Перевірити статистику й обчислити `deltaRR` та `tierStatus` без збереження даних. |
| `analytics_db` | У межах однієї локальної транзакції зберегти матч і статистику гравця або відкотити їх при помилці. |

`roster_db` належить `roster-service`. Її операції включено в дії цього сервісу, щоб зберегти рівно п'ять доріжок із завдання. Сценарій описує роботу з backend; режим `ROSTER_SERVICE === 'mock'` обробляється локально у frontend і сюди не входить.

## Послідовність і REST-виклики

Передумова успішного сценарію: користувач отримав токен, завантажений ростер має стан `LOCKED`, а його `_links` містить `submit_match`. Початковий login і блокування ростеру виконані до цього сценарію.

| Крок | Звідки → куди | HTTP-запит / результат |
| --- | --- | --- |
| 1 | SPA → analytics | `POST /api/v1/matches/submit`, JSON зі статистикою та `Authorization: Bearer <token>`. Адреса і метод беруться з HAL `_links.submit_match`. |
| 2 | analytics → roster | `GET /api/v1/rosters/{rosterId}` з тим самим `Authorization`; успішна відповідь `200` містить стан ростеру. |
| 3 | analytics → rank | `POST /internal/v1/calculate-rating` зі статистикою; відповідь `200` містить `{deltaRR, tierStatus}`. `RankCalculatorClient` не передає `Authorization`. |
| 4 | analytics → roster | `POST /api/v1/rosters/{rosterId}/archive` з `Authorization`; після архівації відповідь `204`. Це відбувається **до** транзакції в `analytics_db`. |
| 5 | analytics → analytics_db | Локальна транзакція JDBI: `INSERT INTO matches`, потім `INSERT INTO match_players`, потім commit. |
| 6, лише при помилці кроку 5 | analytics → roster | Компенсація: `POST /api/v1/rosters/{rosterId}/unarchive` з `Authorization`; при успіху `204`, стан `ARCHIVED → DRAFT`. |
| 7, при успіху | analytics → SPA | `200 OK` з `{matchId, deltaRR, tierStatus}`. |
| 8, після успіху | SPA → roster | `loadRoster()` виконує `GET /api/v1/rosters/r-101` з `Authorization` і `X-Player-Id`, щоб оновити стан та HAL-посилання. `r-101` зараз зафіксовано у frontend. |

`MatchSubmissionRequest` передає `rosterId`, `playerId`, `mapName`, `isWin`, `roundMargin`, `kills`, `deaths`, `assists`, `combatScore`, `isAfk`. `matchId` створюється в analytics через `UUID.randomUUID()`, а значення рейтингу надходять із rank.

## Умови розгалужень і помилки

| Guard condition | Поточна реакція |
| --- | --- |
| Немає ростеру, числових значень форми або `submit_match` | SPA показує локальну помилку без HTTP-запиту submit. |
| Немає непорожнього заголовка з префіксом `Bearer ` | Analytics одразу повертає `401 Unauthorized`. |
| Mock-токен не проходить перевірку в roster | Roster повертає `401`; analytics перехоплює помилку клієнта й повертає SPA `400 Bad Request`. |
| Ростер не знайдено | Roster повертає `404`, analytics перетворює його на `400 Bad Request`. |
| Отримання ростеру завершилося іншою помилкою | Analytics повертає `400 Bad Request`; наступні кроки не виконуються. |
| `status == ARCHIVED` | `409 Conflict`; рейтинг, архівація та SQL не виконуються. |
| `status == DRAFT` або будь-який інший, крім `LOCKED` | `400 Bad Request`. |
| `status == LOCKED` | Продовжити розрахунок рейтингу. |
| Помилка rank / тайм-аут | У `submitMatch()` немає окремого `catch` для цього виклику; виняток виходить у Micronaut, типово як `500`. Архівація та SQL ще не виконувалися. |
| Архівація повернула `409` | Analytics також повертає `409`: ростер могли архівувати між GET та POST. Це обробка отриманої відповіді, а не гарантія від усіх конкурентних запитів. |
| Інша помилка архівації або збій зв'язку | `400 Bad Request`; запис матчу не починається. |
| Збереження завершилося винятком | JDBI відкочує локальну транзакцію, analytics намагається виконати `/unarchive`, потім повертає `500 Internal Server Error`. |
| Компенсація теж завершилася помилкою | Analytics записує `log.warn` і все одно повертає `500`. Відновлення стану ростеру не гарантоване. |
| Транзакцію успішно завершено | `200 OK`, SPA показує результат і завантажує актуальний ростер. |

### Чому 401 / 403 винесено в цільовий фрагмент

`401` означає, що запит не пройшов автентифікацію: користувача не вдалося належно ідентифікувати. `403` означає, що користувача ідентифіковано, але він не має дозволу на дію. Сам по собі неправильний токен не є підставою для `403`.

У репозиторії `JwtTokenService.isValidToken()` перевіряє лише префікс `jwt-token-for-`; це навчальний mock без криптографічної перевірки підпису та строку дії. В analytics перевіряється лише початок заголовка `Bearer `. Окремої перевірки дозволу на submit немає, тому поточний `submitMatch()` не має гілки `403`.

`RosterController.handleDomainError()` вміє перетворювати `FORBIDDEN...` на `403` для інших доменних операцій. Проте `archive()` та `unarchive()` не викликають `ensureCaptain()`, а analytics не передає для них `X-Player-Id`. Напис «Captain Only» в OpenAPI не додає такої перевірки до Java-коду.

Цільовий фрагмент показує вимогу завдання: перевірити дійсність JWT → за відмови `401`; перевірити дозвіл користувача → за відмови `403`; далі перейти до GET ростеру та решти основної діаграми. Конкретну політику доступу треба визначити окремо: умова завдання не встановлює, хто саме може подавати матч. Ці перевірки тут **змодельовано**, реалізація сервісів не змінювалася.

## Зв'язок з DDD, Hexagonal Architecture і DI

`roster-service` є еталонним прикладом розподілу відповідальності. `RosterController` — вхідний HTTP-адаптер: приймає запит та формує HTTP-відповідь. `RosterApplicationService` організовує сценарій: завантажує ростер, викликає доменну операцію та зберігає результат. `Roster` — aggregate root, тобто головний об'єкт, який керує станом ростеру та його правилами. Саме `Roster.archive()` і `Roster.unarchive()` змінюють стан.

`RosterRepository` — порт, інтерфейс доступу до агрегату. `JdbiRosterRepository` — вихідний адаптер, який реалізує цей порт через SQL. Завдяки цьому доменний `Roster` не залежить від PostgreSQL чи HTTP. `RosterId` і `PlayerId` — value objects: окремі типи для ідентифікаторів, що допомагають не переплутати їх призначення.

Конструкторний `jakarta.inject.Inject` передає об'єктам залежності через Micronaut. `@Singleton` у `RosterApplicationService` та `JdbiRosterRepository` означає, що контейнер керує одним екземпляром відповідного bean. `RosterServiceClient` і `RankCalculatorClient` — HTTP-адаптери інтеграції analytics з іншими сервісами; `@Client` дозволяє Micronaut створити їхні реалізації.

У `match-analytics-service` поки використано **Transaction Script**: `MatchController.submitMatch()` одночасно керує HTTP, перевірками, зовнішніми викликами та SQL. Діаграма показує саме цю реалізацію. Майбутнє виділення `Match`, `MatchRepository` та `MatchApplicationService` належить до Лабораторної №1. Аналогічно rank зараз використовує статичну політику `RatingPolicy::defaultCompetitivePolicy`; переведення її на DI належить до Лабораторної №2.

### Що зберігає транзакція і навіщо потрібна компенсація

`INSERT INTO matches` створює запис про матч: ідентифікатор, ростер, карту, результат `WIN` / `LOSS` і різницю раундів. `INSERT INTO match_players` створює пов'язаний запис про гравця: статистику, `delta_rr` та `tier_status`. Зовнішній ключ `match_players.match_id → matches.id` пов'язує ці два записи. `jdbi.useTransaction()` об'єднує їх у локальну транзакцію, щоб звичайна помилка одного INSERT не залишила лише половину даних.

HTTP-архівація в іншому сервісі не входить до цієї транзакції. Тому SQL rollback сам не поверне ростер у попередній стан: для цього analytics явно викликає `/unarchive`. Це компенсаційна дія у стилі Saga. У поточному коді вона переводить ростер у **`DRAFT`, а не `LOCKED`**; перед повторним submit потрібен новий lock-in.

Компенсація виконується один раз і теж може впасти. Крім того, втрата з'єднання під час commit може залишити клієнту невідомий результат транзакції. Отже, цей сценарій не гарантує повної атомарності між сервісами; діаграма показує механізм обробки помилки, який є в коді.

## Джерела в репозиторії

- [Обробник форми, HAL-виклик і loadRoster](../frontend/src/main.js).
- [MatchController.submitMatch: порядок перевірок, архівація, SQL та компенсація](../match-analytics-service/src/main/java/ua/cdu/edu/fotius/fspm/valorant/analytics/infrastructure/rest/MatchController.java).
- [RosterServiceClient: GET, archive, unarchive](../match-analytics-service/src/main/java/ua/cdu/edu/fotius/fspm/valorant/analytics/infrastructure/client/RosterServiceClient.java).
- [RankCalculatorClient: POST calculate-rating](../match-analytics-service/src/main/java/ua/cdu/edu/fotius/fspm/valorant/analytics/infrastructure/client/RankCalculatorClient.java).
- [JwtAuthenticationFilter](../roster-service/src/main/java/ua/cdu/edu/fotius/fspm/valorant/roster/infrastructure/rest/JwtAuthenticationFilter.java) і [JwtTokenService](../roster-service/src/main/java/ua/cdu/edu/fotius/fspm/valorant/roster/application/JwtTokenService.java).
- [RosterController: HTTP-відповіді та HAL](../roster-service/src/main/java/ua/cdu/edu/fotius/fspm/valorant/roster/infrastructure/rest/RosterController.java), [RosterApplicationService](../roster-service/src/main/java/ua/cdu/edu/fotius/fspm/valorant/roster/application/RosterApplicationService.java), [Roster](../roster-service/src/main/java/ua/cdu/edu/fotius/fspm/valorant/roster/domain/model/Roster.java).
- [Порт RosterRepository](../roster-service/src/main/java/ua/cdu/edu/fotius/fspm/valorant/roster/domain/repository/RosterRepository.java) і [адаптер JdbiRosterRepository](../roster-service/src/main/java/ua/cdu/edu/fotius/fspm/valorant/roster/infrastructure/persistence/JdbiRosterRepository.java).
- [RankController: перевірки статистики та виклик політики](../rank-calculator-service/src/main/java/ua/cdu/edu/fotius/fspm/valorant/rank/infrastructure/rest/RankController.java).
- [Міграція таблиць matches і match_players](../match-analytics-service/src/main/resources/db/migration/V1__create_analytics_schema.sql).
- [MatchControllerTest: наявні перевірки успіху, 401, DRAFT, ARCHIVED та помилок інтеграції](../match-analytics-service/src/test/java/ua/cdu/edu/fotius/fspm/valorant/analytics/MatchControllerTest.java).

## Код PlantUML

У коді `|назва|` перемикає доріжку; `:дія;` створює дію; `if` / `else` та `switch` описують альтернативні гілки; `start` / `stop` задають початок і завершення потоку. Додаткові пояснення наведено в тексті документа, щоб діаграми залишалися компактними.

### Основна діаграма: поточна реалізація

```plantuml
@startuml
title POST /api/v1/matches/submit — поточна реалізація репозиторію
skinparam defaultFontName Segoe UI
skinparam defaultFontSize 13
skinparam shadowing false
skinparam backgroundColor white
skinparam activity {
  BackgroundColor #EFF6FF
  BorderColor #334155
  DiamondBackgroundColor #FEF3C7
  DiamondBorderColor #92400E
  StartColor #334155
  EndColor #334155
}
skinparam swimlaneTitleBackgroundColor #DBEAFE
skinparam ArrowColor #475569

|Frontend SPA (Client)|
|match-analytics-service|
|roster-service|
|rank-calculator-service|
|analytics_db|
|Frontend SPA (Client)|
start
:Зібрати MatchSubmissionRequest;\nвзяти token із localStorage;
if (Є currentRoster, числові stats\nі HAL _links.submit_match?) then ([так])
  :POST /api/v1/matches/submit\nза submit_match.href\nAuthorization: Bearer <token>\nContent-Type: application/json;
else ([ні])
  :Показати локальну помилку форми;
  stop
endif

|match-analytics-service|
:MatchController.submitMatch(request, authHeader);
if (Authorization непорожній\nі починається з "Bearer "?) then ([так])
else ([ні])
  :HTTP 401 Unauthorized;
  |Frontend SPA (Client)|
  :Показати помилку авторизації;
  stop
endif
|match-analytics-service|
:REST GET /api/v1/rosters/{rosterId}\nRosterServiceClient.getRoster()\nПередати Authorization;

|roster-service|
:JwtAuthenticationFilter:\nперевірити mock-токен\nчерез JwtTokenService.isValidToken();
if (Токен має префікс\njwt-token-for-?) then ([так])
  :RosterController.getRoster()\n→ RosterApplicationService.getRoster()\n→ RosterRepository.findById();
  if (Ростер знайдено?) then ([так])
    :HTTP 200 + RosterResponse\nзі status та HAL _links;
  else ([ні])
    :HTTP 404 Not Found;
  endif
else ([ні])
  :HTTP 401 Unauthorized;
endif

|match-analytics-service|
if (GET завершився успішно?) then ([так])
else ([HTTP 404 / 401 / інша помилка])
  :HTTP 400 Bad Request\n404 → Roster not found;\nрешта → Could not verify roster status;
  |Frontend SPA (Client)|
  :Показати помилку подання матчу;
  stop
endif
|match-analytics-service|
switch (roster.status)
case ([ARCHIVED])
  :HTTP 409 Conflict\nMatch already submitted;
  |Frontend SPA (Client)|
  :Показати Match Already Submitted;
  stop
case ([DRAFT / інший стан])
  |match-analytics-service|
  :HTTP 400 Bad Request\nRoster must be LOCKED;
  |Frontend SPA (Client)|
  :Показати помилку стану ростеру;
  stop
case ([LOCKED])
  |match-analytics-service|
  :Згенерувати matchId = UUID;\nREST POST /internal/v1/calculate-rating\nRankCalculatorClient.calculateRating(stats);
endswitch

|rank-calculator-service|
:RankController.calculateRating():\nперевірити @Valid stats;\nRatingPolicy::defaultCompetitivePolicy\nобчислює deltaRR та tierStatus;
if (Обчислення успішне?) then ([так])
  :HTTP 200\n{deltaRR, tierStatus};
else ([помилка валідації / обчислення])
  :Повернути помилку HTTP;
  |match-analytics-service|
  :Виняток клієнта не перехоплюється\nв submitMatch();\nтипово HTTP 500 від Micronaut;
  |Frontend SPA (Client)|
  :Показати помилку подання матчу;
  stop
endif

|match-analytics-service|
:REST POST /api/v1/rosters/{rosterId}/archive\nRosterServiceClient.archiveRoster()\nПередати Authorization;
|roster-service|
:Перевірити токен;\nRosterApplicationService.archive()\n→ Roster.archive()\n→ RosterRepository.save();
:Повернути HTTP 204 після збереження\nARCHIVED у roster_db\nабо помилку HTTP;
|match-analytics-service|
switch (Результат archive)
case ([HTTP 409])
  :HTTP 409 Conflict\nРостер уже архівовано;
  |Frontend SPA (Client)|
  :Показати Match Already Submitted;
  stop
case ([інша помилка / збій зв'язку])
  |match-analytics-service|
  :HTTP 400 Bad Request\nFailed to archive roster;
  |Frontend SPA (Client)|
  :Показати помилку;\nзапис матчу не виконувався;
  stop
case ([HTTP 204])
  |match-analytics-service|
  :jdbi.useTransaction(handle → ...)\nпочати локальну транзакцію;
endswitch

|analytics_db|
:BEGIN;\nINSERT INTO matches (...);\nINSERT INTO match_players (...);
if (Обидва INSERT та COMMIT успішні?) then ([так])
  :COMMIT;\nматч і статистику зафіксовано;
else ([виняток збереження])
  :ROLLBACK локальної транзакції\nчерез JDBI;
  |match-analytics-service|
  :Компенсаційний REST-виклик\nPOST /api/v1/rosters/{rosterId}/unarchive\nRosterServiceClient.unarchiveRoster()\nПередати Authorization;
  |roster-service|
  :Перевірити токен;\nRosterApplicationService.unarchive()\n→ Roster.unarchive()\n→ RosterRepository.save();
  if (Компенсація успішна?) then ([так])
    :ARCHIVED → DRAFT у roster_db;\nHTTP 204 No Content;
  else ([помилка])
    :Повернути помилку;\nстан ростеру не гарантований;
  endif
  |match-analytics-service|
  :При збої компенсації — log.warn;\nв обох випадках HTTP 500\nFailed to persist match;
  |Frontend SPA (Client)|
  :Показати помилку подання матчу;
  stop
endif

|match-analytics-service|
:HTTP 200 OK\nMatchSubmissionResponse\n{matchId, deltaRR, tierStatus};
|Frontend SPA (Client)|
:Перевірити res.ok та isValidMatchResult();\nпоказати результат через renderMatchResult();
:loadRoster(): REST GET /api/v1/rosters/r-101\nAuthorization + X-Player-Id;
|roster-service|
:Перевірити токен; прочитати ростер;\nHTTP 200 + HAL зі status = ARCHIVED\nабо помилка оновлення;
|Frontend SPA (Client)|
:Оновити ростер та доступні дії\nабо показати помилку його завантаження;
stop
@enduml
```

### Цільовий фрагмент: вимога JWT / 403

```plantuml
@startuml
title POST /api/v1/matches/submit — цільовий фрагмент 401 / 403 із завдання
skinparam defaultFontName Segoe UI
skinparam defaultFontSize 14
skinparam shadowing false
skinparam backgroundColor white
skinparam activityBackgroundColor #FFF7ED
skinparam activityBorderColor #9A3412
skinparam swimlaneTitleBackgroundColor #FFEDD5

|Frontend SPA (Client)|
start
:POST /api/v1/matches/submit\nAuthorization: Bearer <JWT>;
|match-analytics-service|
if (Bearer JWT присутній і дійсний?\nПідпис, строк дії, issuer / audience) then ([ні])
  :HTTP 401 Unauthorized;
  |Frontend SPA (Client)|
  :Показати помилку авторизації;
  stop
else ([так])
  |match-analytics-service|
  if (Ідентифікований користувач має\nправо submit за узгодженою політикою?) then ([ні])
    :HTTP 403 Forbidden;
    |Frontend SPA (Client)|
    :Показати відмову в доступі;
    stop
  else ([так])
    |match-analytics-service|
    :Продовжити основну діаграму:\nGET roster → перевірка status →\nрейтинг → archive → транзакція БД\n→ за потреби unarchive;
    stop
  endif
endif
@enduml
```

## Повторний експорт і перевірка

PNG експортовано з наведених `.puml` через PlantUML 1.2025.2. Якщо JAR розміщено в `build/docs-tools/plantuml-1.2025.2.jar`, з кореня репозиторію можна перевірити синтаксис і повторити експорт у PowerShell:

```powershell
java '-Djava.awt.headless=true' '-DPLANTUML_LIMIT_SIZE=16384' -jar build/docs-tools/plantuml-1.2025.2.jar -charset UTF-8 -checkonly docs/01-matches-submit.puml docs/01-matches-submit-auth-target.puml
java '-Djava.awt.headless=true' '-DPLANTUML_LIMIT_SIZE=16384' -jar build/docs-tools/plantuml-1.2025.2.jar -charset UTF-8 -tpng docs/01-matches-submit.puml docs/01-matches-submit-auth-target.puml
```

`-checkonly` перевіряє синтаксис, `-tpng` створює PNG поруч із джерелом, `-charset UTF-8` зберігає українські написи. Ліміт розміру збільшено, щоб довга діаграма не обрізалася. Сам JAR є локальним інструментом у проігнорованій директорії `build/` і не додається до репозиторію. Якщо редагуєте `.puml`, синхронізуйте відповідний блок у цьому Markdown та повторіть експорт.

Синтаксична перевірка діаграми не замінює тести застосунку. Наявні `MatchControllerTest` використовують mock HTTP-клієнтів; перевірки міжсервісної валідації токена та збоїв компенсації не слід вважати покритими цими тестами. Для інтеграційних тестів із PostgreSQL потрібен доступний Docker / Testcontainers.

Команда перевірки backend із кореня репозиторію:

```bash
./gradlew test
```
