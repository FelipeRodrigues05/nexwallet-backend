package dev.labs.nexwallet;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@Disabled("Requires running infrastructure (PostgreSQL, RabbitMQ)")
class NexWalletApplicationTests {

    @Test
    void contextLoads() {
    }

}
