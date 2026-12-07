package ma.enset.api;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class BeneficiaryIds {
    private BeneficiaryIds() { }
    public static String fromRib(String rib) {
        return UUID.nameUUIDFromBytes(("beneficiary:" + rib).getBytes(StandardCharsets.UTF_8)).toString();
    }
}
