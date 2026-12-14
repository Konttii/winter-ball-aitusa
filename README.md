# Winter Ball — AITUSA (Telegram Mini App)

Telegram Mini App для регистрации студентов Astana IT University на **Winter Ball — AITUSA** (Java 21, Spring Boot 3.4, PostgreSQL, Flyway).

## Возможности
- **Авторизация Telegram WebApp:** серверная проверка HMAC-SHA256 подписи `initData` и срока `auth_date`.
- **1 Telegram-аккаунт = 1 регистрация:** защита на уровне сервиса и `UNIQUE`-ограничений PostgreSQL.
- **Корпоративная почта AITU:** строгая проверка формата `^\d{6}@astanait\.edu\.kz$` и подтверждение неповторяющимся 6-значным OTP-кодом через SMTP (с таймером повторной отправки и лимитом попыток).
- **Бан-лист:** проверка таблицы `banned_students` по `telegram_id` и `email` до отправки кода и при регистрации.
- **Лимит мест на ивент:** переменная `MAX_REGISTRATIONS` (`0` — без лимита) закрывает регистрацию при заполнении мест.
- **QR-билет и сканер организаторов:** уникальный QR-токен `WB-...`, отправка QR прямо в чат Telegram, доступ к кнопке сканера и бан-листу только для Telegram ID из `SB_USERS`, нативная камера Telegram, вывод ФИО/группы/почты/`@username` и отметка входа (`check-in`) с защитой от повторного прохода.
- **Rate Limiter:** ограничение запросов по IP (отдельные лимиты для отправки писем, проверки кодов/токенов и общего API).
- **Поддержка:** кликабельная ссылка на Telegram поддержки (`SUPPORT_TELEGRAM`) на всех экранах ошибок и бана.

## Переменные окружения (`.env`)

Создайте файл `.env` в корне проекта (он уже добавлен в `.gitignore`) и заполните:

| Переменная | Обязательно | Пример / По умолчанию | Описание |
|---|---|---|---|
| `PORT` | Нет | `8080` | Порт HTTP-сервера |
| `DB_URL` | Да | `jdbc:postgresql://localhost:5432/winter_ball` | JDBC URL базы PostgreSQL |
| `DB_USER` | Да | `postgres` | Пользователь PostgreSQL |
| `DB_PASSWORD` | Да | `strong_password` | Пароль PostgreSQL |
| `TELEGRAM_BOT_TOKEN` | Да | `123456:ABC-DEF...` | Токен Telegram-бота от `@BotFather` |
| `TELEGRAM_ALLOW_DEV_MODE` | Нет | `false` | Локальный тест без Telegram (`?dev_tg_id=123`) |
| `SMTP_HOST` | Нет | `smtp.gmail.com` | SMTP-сервер для отправки OTP |
| `SMTP_PORT` | Нет | `587` | Порт SMTP (STARTTLS) |
| `MAIL_USERNAME` | Да | `yourmail@gmail.com` | Почта отправителя |
| `APP_PASSWORD` | Да | `xxxx xxxx xxxx xxxx` | App Password почты (используется и для SMTP, и для HMAC-генерации OTP) |
| `SB_USERS` | Да | `123456789,987654321` | Telegram ID организаторов через запятую (только у них видна кнопка сканера и бан-листа) |
| `MAX_REGISTRATIONS` | Нет | `0` | Лимит участников (`0` = без ограничения, например `500`) |
| `SUPPORT_TELEGRAM` | Да | `@your_username` | Контакт поддержки в Telegram на экранах ошибок |

## Быстрый запуск

```bash
# 1. Поднять PostgreSQL
docker compose up -d

# 2. Создать и заполнить .env
touch .env

# 3. Собрать и запустить приложение
mvn spring-boot:run
```

Или собрать JAR и запустить:

```bash
mvn clean package
java -jar target/winter-ball-0.1.0.jar
```

## Добавление студента в бан-лист

```sql
INSERT INTO banned_students (email, telegram_id, reason)
VALUES ('250001@astanait.edu.kz', NULL, 'Нарушение правил мероприятия');
```

## Подключение к Telegram Mini App
1. Разверните сервис за HTTPS (например, Nginx + Let's Encrypt, Railway, Render или Cloudflare Tunnel).
2. В `@BotFather` откройте вашего бота → **Menu Button** или **Mini Apps** → укажите HTTPS URL приложения.
3. Организаторы, чьи Telegram ID добавлены в `SB_USERS` в `.env`, автоматически видят кнопку **«Сканер»** в шапке Mini App (с вкладками сканера QR и управления бан-листом).
