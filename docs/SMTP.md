# SMTP / password reset email

Password reset works without SMTP: tokens are stored server-side and can be applied via `POST /api/v1/auth/reset-password`.

## Enable email delivery

Set in `.env` (see `.env.example`):

```env
SMTP_HOST=smtp.example.com
SMTP_PORT=587
SMTP_USERNAME=...
SMTP_PASSWORD=...
SMTP_FROM=noreply@example.com
PUBLIC_BASE_URL=https://api.example.com
```

When `SMTP_HOST` is blank, `MailService` skips sending and only logs that the token was issued (never logs the raw token).
