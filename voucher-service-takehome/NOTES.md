# Notes

## What changed and why

Each campaign now stores `max_redemptions_per_user`. Existing campaigns are seeded with `2`, which is also the column default.

`POST /vouchers/{code}/redeem` counts rows in `redemption` for that campaign and user. If the count is already at the cap, the call returns `FAILED` with `User has reached the redemption limit for this campaign` and does not change the voucher, the stock, or the redemption table. The response shape matches the other redeem failures.

A voided voucher still counts. `voidVoucher` only sets the voucher status to `VOID`. It leaves the redemption row in place, so the slot is not returned. That matches the seed data: `user-99` has two redemption rows on campaign 1 (`RAYA-0004` still redeemed, `RAYA-0005` later voided) and is already at the default cap. The same user can still redeem on campaign 2.

`redeem` is `@Transactional` so the count and the three writes commit together on one instance.

`RAYA-0007` was added to the seed so a test can show `user-99` being rejected without consuming a code the other tests redeem.

## What I left alone

- The cap and the stock check are both check-then-write. Two requests can both read a count under the cap and both insert. Three instances behind a load balancer make that worse, and they would not even share this database: H2 is in-memory per process, so each instance has its own campaigns, stock, and redemption history. I did not add row locks or a distributed lock.
- `void` still does not restore stock or delete the redemption.
- Campaign 1 `remaining_stock` is still 100 even though `RAYA-0004` is already redeemed.
- Voucher status is still a string, dependencies are still field-injected, timestamps are still `java.util.Date`, and a failed audit call is still only logged.
- Campaign stats do not expose the cap. The brief did not ask for that.

## What I would do next

- Make the stock decrement and the cap check safe under concurrency on a shared database: lock the campaign row, or store the user's redemption count and update it conditionally.
- Give `void` an explicit policy. Either it returns the slot and the stock, or the API says a void does not.
- Reconcile `remaining_stock` with vouchers that are already redeemed in the seed.
- Stop sharing one Spring Boot test database across tests that mutate vouchers. A failed test today can make the next one fail for the wrong reason.

## Reflections

**What did you get wrong first, and how did you notice?**

I first treated a later `VOID` as not counting toward the cap, and only counted vouchers still in `REDEEMED`. Reading `voidVoucher` showed it never deletes the redemption row, and the seed already gives `user-99` two rows on campaign 1, one of them for `RAYA-0005`. Counting only current `REDEEMED` vouchers would have left that user one slot under the default of 2, so the sample history would not sit on the cap. The count is `countByCampaignIdAndUserId` on `redemption` instead.

**Which AI suggestion did you reject, and why?**

Locking the campaign row, or adding a distributed lock, so three instances could not overshoot the cap. That is the right follow-up once the service shares a database. It does not fix in-memory H2, and the exercise is small enough that hiding the race would make the load-balancer question harder to answer honestly. The redeem method is transactional, and the race is written down above.

**What took you longest?**

The existing tests share one `@SpringBootTest` database and already redeem `RAYA-0001`. Sorting out which codes were still free, and adding `RAYA-0007` so the "already at the cap" case does not collide with "two succeed, the third fails", took longer than the check in `redeem`.
