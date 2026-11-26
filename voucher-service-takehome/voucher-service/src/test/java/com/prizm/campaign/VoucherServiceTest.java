package com.prizm.campaign;

import com.prizm.campaign.dto.RedeemResponse;
import com.prizm.campaign.repository.VoucherRepository;
import com.prizm.campaign.service.VoucherService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class VoucherServiceTest {

    private static final String LIMIT_MESSAGE =
            "User has reached the redemption limit for this campaign";

    @Autowired
    private VoucherService voucherService;

    @Autowired
    private VoucherRepository voucherRepository;

    @Test
    void redeemActiveVoucherSucceeds() {
        RedeemResponse res = voucherService.redeem("RAYA-0001", "user-1");
        assertEquals("OK", res.getResult());
    }

    @Test
    void redeemAlreadyRedeemedVoucherFails() {
        RedeemResponse res = voucherService.redeem("RAYA-0004", "user-2");
        assertEquals("FAILED", res.getResult());
    }

    @Test
    void redeemUnknownCodeFails() {
        RedeemResponse res = voucherService.redeem("NOPE-9999", "user-3");
        assertEquals("FAILED", res.getResult());
    }

    @Test
    void userCanRedeemUpToTheCampaignLimit() {
        assertEquals("OK", voucherService.redeem("RAYA-0002", "user-limit").getResult());
        assertEquals("OK", voucherService.redeem("RAYA-0003", "user-limit").getResult());

        RedeemResponse third = voucherService.redeem("RAYA-0006", "user-limit");
        assertEquals("FAILED", third.getResult());
        assertEquals(LIMIT_MESSAGE, third.getMessage());
        assertEquals("ACTIVE", voucherRepository.findByCode("RAYA-0006").getStatus());
    }

    @Test
    void userAlreadyAtLimitCannotRedeemAnotherVoucherInTheSameCampaign() {
        RedeemResponse res = voucherService.redeem("RAYA-0007", "user-99");
        assertEquals("FAILED", res.getResult());
        assertEquals(LIMIT_MESSAGE, res.getMessage());
        assertEquals("ACTIVE", voucherRepository.findByCode("RAYA-0007").getStatus());
    }

    @Test
    void redemptionLimitIsPerCampaign() {
        RedeemResponse res = voucherService.redeem("MRDK-0001", "user-99");
        assertEquals("OK", res.getResult());
    }
}
