package com.jobskills;

import com.jobskills.testsupport.TestDatabaseGuard;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

/**
 * The application context loads against the guarded test database only. This was
 * a bare {@code @SpringBootTest}, which meant it started on whatever datasource
 * the developer's environment happened to point at.
 */
@SpringBootTest
@ActiveProfiles(TestDatabaseGuard.TEST_PROFILE)
@ContextConfiguration(initializers = TestDatabaseGuard.class)
class JobSkillsMatchingSystemApplicationTests {

    @Test
    void contextLoads() {
    }
}
