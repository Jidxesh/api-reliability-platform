package dev.jidnesh.arp.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OnRoleConditionTest {

    @Test
    void parsesCommaSeparatedRoles() {
        assertThat(OnRoleCondition.activeRoles(" API , worker,,")).containsExactlyInAnyOrder("api", "worker");
        assertThat(OnRoleCondition.activeRoles("all")).containsExactly("all");
    }
}
