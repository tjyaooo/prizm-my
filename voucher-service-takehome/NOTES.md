# Notes

## What changed and why

Each campaign now stores `max_redemptions_per_user`. Existing campaigns are seeded with `2`, which is also the column default.

`POST /vouchers/{code}/redeem` counts rows in `redemption` for that campaign and user. If the count is already at the cap, the call returns `FAILED` with `User has reached the redemption limit for this campaign` and does not change the voucher, the stock, or the redemption table. The response shape matches the other redeem failures.

`redeem` is `@Transactional` so the count and the three writes commit together on one instance.


## What I left alone
- H2 is in-memory per process, so each instance has its own campaigns, stock, and redemption history. 
- The cap and the stock check are both check-then-write. Two requests can both read a count under the cap and both insert.
- No row locks or a distributed lock are added.
- Voucher status is still a string, timestamps are still `java.util.Date`, we shoudl use java.time instead, as `java.util.Date` is mutable after it is created.
- and a failed audit call is still only logged.
`catch (Exception e) {
            log.error("audit call failed");
        }`
we can better handle this exception by logging more details.


## What I would do next

- Make the stock decrement and the cap check safe under concurrency on a shared database: lock the campaign row, or store the user's redemption count and update it conditionally.
- Stop sharing one Spring Boot test database across tests that mutate vouchers. A failed previous test can make the next one fail unexpectedly.
- Code refactoring, maybe avoid using hard string comparisons in voucher status
More ideal to use an enum to keep track of valid values


## Reflections

**What did you get wrong first, and how did you notice?**

I mistook `VOID` voucher as canceling the redemption, and only counted vouchers still in `REDEEMED`. Reading `voidVoucher` showed it never deletes the redemption row. The count is `countByCampaignIdAndUserId` on `redemption` instead.

**Which AI suggestion did you reject, and why?**

Locking the campaign row, or adding a distributed lock, so three instances could not overshoot the cap. That is the right follow-up once the service shares a database. It does not fix in-memory H2.

**What took you longest?**

The existing tests share one `@SpringBootTest` database and already redeem `RAYA-0001`. As earlier test cases mutate test data and would affect subsequent test cases, I took longer than expected to keep track on this.
