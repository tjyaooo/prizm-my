---
name: Per-user redemption limit
overview: Add a per-campaign cap on how many vouchers one user may redeem, defaulting existing campaigns to 2, and reject redeems past that cap with the same FAILED response the service already uses.
todos:
  - id: schema-model
    content: Add max_redemptions_per_user (default 2) to schema, seed, and Campaign
    status: pending
  - id: enforce
    content: Count redemptions per campaign+user and reject redeem before any write
    status: pending
  - id: tests
    content: Cover at-limit, under-limit, and per-campaign isolation without colliding with existing tests
    status: pending
  - id: notes-readme
    content: Update README and write NOTES.md, including what was deliberately left unchanged
    status: pending
isProject: false
---

# Per-user redemption limit

The brief asks for one feature: each campaign stores how many vouchers a single user may redeem in that campaign. Existing campaigns default to **2**. A redeem past the cap is rejected with a clear reason. Scope stays inside the current redeem path; no new endpoints.

## How it works today

[`VoucherService.redeem`](voucher-service/src/main/java/com/prizm/campaign/service/VoucherService.java) checks voucher existence, status, campaign active, and stock, then writes the voucher, decrements stock, and inserts a `redemption` row. Failures already return `RedeemResponse.fail(message)` with `result=FAILED` (HTTP 200). There is no per-user count.

Seed data in [`data.sql`](voucher-service/src/main/resources/data.sql): `user-99` has two `redemption` rows on campaign 1 (`RAYA-0004` still `REDEEMED`, `RAYA-0005` later `VOID`). That history is exactly the default cap.

```mermaid
flowchart TD
  redeem[POST redeem] --> voucher{voucher exists and ACTIVE}
  voucher -->|no| failEarly[FAILED existing reasons]
  voucher -->|yes| campaign{campaign active and in stock}
  campaign -->|no| failEarly
  campaign -->|yes| cap{user redemption count less than cap}
  cap -->|no| failLimit["FAILED user redemption limit"]
  cap -->|yes| write[mark redeemed, decrement stock, insert redemption]
```

## Decision: what counts toward the cap

Count rows in `redemption` for `(campaign_id, user_id)`, including a voucher later marked `VOID`.

`voidVoucher` only flips voucher status. It does not delete the redemption row or restore stock, so a void does not give the slot back. With that rule, `user-99` is already at the default of 2 on campaign 1 and cannot redeem another ACME voucher, while the same user can still redeem on campaign 2. Call this out in `NOTES.md`.

## Code changes

1. **Schema and seed** — [`schema.sql`](voucher-service/src/main/resources/schema.sql): add `max_redemptions_per_user INT NOT NULL DEFAULT 2` on `campaign`. [`data.sql`](voucher-service/src/main/resources/data.sql): set `2` on campaigns 1–3, and add one extra `ACTIVE` voucher (for example `RAYA-0007`) so the “already at the cap” test does not consume a code the success-path test needs. JPA `ddl-auto` is `none`, so the SQL file is the source of truth.
2. **Model** — [`Campaign.java`](voucher-service/src/main/java/com/prizm/campaign/model/Campaign.java): map `maxRedemptionsPerUser` the same way as `totalStock` / `remainingStock`.
3. **Count** — [`RedemptionRepository.java`](voucher-service/src/main/java/com/prizm/campaign/repository/RedemptionRepository.java): `long countByCampaignIdAndUserId(Long campaignId, String userId)`.
4. **Enforce before any write** — in `redeem`, after the active and stock checks and before `voucher.setStatus("REDEEMED")`: if `count >= campaign.getMaxRedemptionsPerUser()`, return `RedeemResponse.fail(...)` with a message that names the limit (for example `User has reached the redemption limit for this campaign`). Same response shape as the other failures. Do not touch voucher, stock, or redemption on this path.
5. **Transaction** — put `@Transactional` on `redeem` so the count and the three writes commit together on one instance. This does not close the check-then-act race under concurrency; leave that for `NOTES.md` and the recording. Do not add locks, version columns, or a distributed guard.
6. **Tests** — extend [`VoucherServiceTest.java`](voucher-service/src/test/java/com/prizm/campaign/VoucherServiceTest.java). The class is a shared `@SpringBootTest` with no rollback, and existing tests already redeem `RAYA-0001`. New cases must use other codes:
   - Fresh user, campaign 1: two redeems succeed (`RAYA-0002`, `RAYA-0003`), the third (`RAYA-0006`) fails with the limit message and does not change that voucher.
   - `user-99` redeeming the extra active code fails because of the two existing rows, and that voucher stays `ACTIVE`.
   - `user-99` can still redeem `MRDK-0001` on campaign 2 (limit is per campaign).
   - Keep the three existing tests. Also assert the limit message, not only `FAILED`.
7. **README** — one line on `POST /vouchers/{code}/redeem` in [`voucher-service/README.md`](voucher-service/README.md): campaigns cap redeems per user, default 2.

## Leave alone

These are real, and they belong in `NOTES.md` as deliberate non-changes:

- Stock and the new cap are both check-then-write. Three instances behind a load balancer can overshoot stock and the per-user cap. In-memory H2 is also per process, so three instances would not even share data.
- `void` does not restore stock or remove the redemption.
- Campaign 1 `remaining_stock` is still 100 even though `RAYA-0004` is already redeemed.
- String statuses, field injection, `java.util.Date`, and audit failures that are only logged.
- Stats payload stays as it is. The brief does not ask to expose the cap.

## Submission pieces that are not code

The brief also wants incremental commits (do not squash), a root [`NOTES.md`](NOTES.md) (what changed, what was left, what you’d do next, plus the three reflection answers), the raw AI transcript, and a 5–10 minute screen recording. Those last two are yours to export and record. `gradlew.bat` is already named correctly in this checkout.---
name: Per-user redemption limit
overview: Add a per-campaign cap on how many vouchers one user may redeem, defaulting existing campaigns to 2, and reject redeems past that cap with the same FAILED response the service already uses.
todos:
  - id: schema-model
    content: Add max_redemptions_per_user (default 2) to schema, seed, and Campaign
    status: pending
  - id: enforce
    content: Count redemptions per campaign+user and reject redeem before any write
    status: pending
  - id: tests
    content: Cover at-limit, under-limit, and per-campaign isolation without colliding with existing tests
    status: pending
  - id: notes-readme
    content: Update README and write NOTES.md, including what was deliberately left unchanged
    status: pending
isProject: false
---

# Per-user redemption limit

The brief asks for one feature: each campaign stores how many vouchers a single user may redeem in that campaign. Existing campaigns default to **2**. A redeem past the cap is rejected with a clear reason. Scope stays inside the current redeem path; no new endpoints.

## How it works today

[`VoucherService.redeem`](voucher-service/src/main/java/com/prizm/campaign/service/VoucherService.java) checks voucher existence, status, campaign active, and stock, then writes the voucher, decrements stock, and inserts a `redemption` row. Failures already return `RedeemResponse.fail(message)` with `result=FAILED` (HTTP 200). There is no per-user count.

Seed data in [`data.sql`](voucher-service/src/main/resources/data.sql): `user-99` has two `redemption` rows on campaign 1 (`RAYA-0004` still `REDEEMED`, `RAYA-0005` later `VOID`). That history is exactly the default cap.

```mermaid
flowchart TD
  redeem[POST redeem] --> voucher{voucher exists and ACTIVE}
  voucher -->|no| failEarly[FAILED existing reasons]
  voucher -->|yes| campaign{campaign active and in stock}
  campaign -->|no| failEarly
  campaign -->|yes| cap{user redemption count less than cap}
  cap -->|no| failLimit["FAILED user redemption limit"]
  cap -->|yes| write[mark redeemed, decrement stock, insert redemption]
```

## Decision: what counts toward the cap

Count rows in `redemption` for `(campaign_id, user_id)`, including a voucher later marked `VOID`.

`voidVoucher` only flips voucher status. It does not delete the redemption row or restore stock, so a void does not give the slot back. With that rule, `user-99` is already at the default of 2 on campaign 1 and cannot redeem another ACME voucher, while the same user can still redeem on campaign 2. Call this out in `NOTES.md`.

## Code changes

1. **Schema and seed** — [`schema.sql`](voucher-service/src/main/resources/schema.sql): add `max_redemptions_per_user INT NOT NULL DEFAULT 2` on `campaign`. [`data.sql`](voucher-service/src/main/resources/data.sql): set `2` on campaigns 1–3, and add one extra `ACTIVE` voucher (for example `RAYA-0007`) so the “already at the cap” test does not consume a code the success-path test needs. JPA `ddl-auto` is `none`, so the SQL file is the source of truth.
2. **Model** — [`Campaign.java`](voucher-service/src/main/java/com/prizm/campaign/model/Campaign.java): map `maxRedemptionsPerUser` the same way as `totalStock` / `remainingStock`.
3. **Count** — [`RedemptionRepository.java`](voucher-service/src/main/java/com/prizm/campaign/repository/RedemptionRepository.java): `long countByCampaignIdAndUserId(Long campaignId, String userId)`.
4. **Enforce before any write** — in `redeem`, after the active and stock checks and before `voucher.setStatus("REDEEMED")`: if `count >= campaign.getMaxRedemptionsPerUser()`, return `RedeemResponse.fail(...)` with a message that names the limit (for example `User has reached the redemption limit for this campaign`). Same response shape as the other failures. Do not touch voucher, stock, or redemption on this path.
5. **Transaction** — put `@Transactional` on `redeem` so the count and the three writes commit together on one instance. This does not close the check-then-act race under concurrency; leave that for `NOTES.md` and the recording. Do not add locks, version columns, or a distributed guard.
6. **Tests** — extend [`VoucherServiceTest.java`](voucher-service/src/test/java/com/prizm/campaign/VoucherServiceTest.java). The class is a shared `@SpringBootTest` with no rollback, and existing tests already redeem `RAYA-0001`. New cases must use other codes:
   - Fresh user, campaign 1: two redeems succeed (`RAYA-0002`, `RAYA-0003`), the third (`RAYA-0006`) fails with the limit message and does not change that voucher.
   - `user-99` redeeming the extra active code fails because of the two existing rows, and that voucher stays `ACTIVE`.
   - `user-99` can still redeem `MRDK-0001` on campaign 2 (limit is per campaign).
   - Keep the three existing tests. Also assert the limit message, not only `FAILED`.
7. **README** — one line on `POST /vouchers/{code}/redeem` in [`voucher-service/README.md`](voucher-service/README.md): campaigns cap redeems per user, default 2.

## Leave alone

These are real, and they belong in `NOTES.md` as deliberate non-changes:

- Stock and the new cap are both check-then-write. Three instances behind a load balancer can overshoot stock and the per-user cap. In-memory H2 is also per process, so three instances would not even share data.
- `void` does not restore stock or remove the redemption.
- Campaign 1 `remaining_stock` is still 100 even though `RAYA-0004` is already redeemed.
- String statuses, field injection, `java.util.Date`, and audit failures that are only logged.
- Stats payload stays as it is. The brief does not ask to expose the cap.

## Submission pieces that are not code

The brief also wants incremental commits (do not squash), a root [`NOTES.md`](NOTES.md) (what changed, what was left, what you’d do next, plus the three reflection answers), the raw AI transcript, and a 5–10 minute screen recording. Those last two are yours to export and record. `gradlew.bat` is already named correctly in this checkout.