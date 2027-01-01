[中文](README.md) | [English](README.en.md)

# ConferenceDesk · Conference registration and check-in

[知华科技 · ZhuaTech](https://www.zhuatech.cn/) · 上海如静知华信息科技有限公司 · v1.0.0 · Spring Boot 4.0.7 · Vue 3 · MySQL 8.4

Run multiple conferences with separate ticket limits, speakers, parallel sessions and channel links. Attendees can register a party, track their place on a waitlist and present one QR pass. The interface and operations manual are in Chinese.

Licensing and customization · WeChat zhuatech / zhuatech2 · [han@zhuatech.cn](mailto:han@zhuatech.cn) · [jack@zhuatech.cn](mailto:jack@zhuatech.cn) · WhatsApp [+86 17521234993](https://wa.me/8617521234993)

[Operations guide in Chinese](docs/operations.md) · [Non-commercial license](LICENSE)

![Meetings](docs/images/desk1440.png)

## Local deployment

Use Node.js 24.19 and Docker Compose v2 in a new directory. The setup script creates private credentials once. Sign in as admin at [/admin.html](http://127.0.0.1:4450/admin.html) using ADMIN_PASSWORD from .env, change the password and create the attendee accounts. Open [the attendee portal](http://127.0.0.1:4450/) in another session.

```sh
node scripts/init-env.js
docker compose up -d --build --wait --wait-timeout 240
```

Spring Boot, Flyway and MySQL persist registrations, stored credit, refund entries, commissions and audit history. Vue serves both clients through NGINX. Stored credit and messages are internal. Commission settlement records an accounting entry only. No WeChat, SMS, bank transfer, identity service or gate equipment is connected. The [CI workflow](.github/workflows/check.yml) runs [integration and browser tests](test) on disposable data.

## Screens from a local test

### Registrations

![Registrations](docs/images/bookings.png)

### Programme

![Programme](docs/images/agenda.png)

### Channels

![Channels](docs/images/channels.png)

### Daily-totals

![Daily-totals](docs/images/daily.png)

| Mobile-console | Speakers | Contacts |
| --- | --- | --- |
| ![Mobile-console](docs/images/desk390.png) | ![Speakers](docs/images/guestdetail390.png) | ![Contacts](docs/images/apply.png) |

| Ticket | Check-in | Admission |
| --- | --- | --- |
| ![Ticket](docs/images/ticket.png) | ![Check-in](docs/images/gate.png) | ![Admission](docs/images/checked.png) |

[Quotas](docs/images/tiers.png) · [Guests](docs/images/guests.png) · [Waitlist](docs/images/wait.png) · [Refunds](docs/images/returns.png) · [Transactions](docs/images/ledger.png) · [Inbox](docs/images/inbox.png) · [Accounts](docs/images/accounts.png) · [Audit](docs/images/audit.png) · [Editor](docs/images/edit.png) · [Conflict](docs/images/conflict.png) · [Retry](docs/images/retry.png) · [Mobile-roster](docs/images/bookings360.png) · [Attendee-portal](docs/images/guest1440.png)

## Support and terms

Include versions, steps and sanitized screenshots in [issues](https://github.com/zhuatech-han/zhuatech-conferencedesk/issues). Include regression tests with contributions. Report security concerns privately to [han@zhuatech.cn](mailto:han@zhuatech.cn).

The source is available for personal study, technical research and non-commercial exchange. Commercial use, enterprise deployment and custom development require prior written authorization. Provided as is without warranty under the [ZhuaTech Non-Commercial Source License](LICENSE). [Third-party terms](vendor/README.md) remain in effect. Design process adapted from [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).


| WeChat zhuatech | WeChat zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="WeChat zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="WeChat zhuatech2"> |
