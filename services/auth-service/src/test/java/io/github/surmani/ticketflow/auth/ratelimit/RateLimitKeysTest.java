package io.github.surmani.ticketflow.auth.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RateLimitKeysTest {

    @Test
    void ipv6AddressesCountAsTheirSlash64Network() {
        assertThat(RateLimitKeys.network("2001:db8:1:2:aaaa:bbbb:cccc:dddd")).isEqualTo("2001:db8:1:2:0:0:0:0/64");
        assertThat(RateLimitKeys.forIp("2001:db8:1:2::1")).isEqualTo(RateLimitKeys.forIp("2001:db8:1:2:ffff::9"));
        assertThat(RateLimitKeys.forIp("2001:db8:1:2::1")).isNotEqualTo(RateLimitKeys.forIp("2001:db8:1:3::1"));
    }

    @Test
    void ipv4AddressesCountOneByOne() {
        assertThat(RateLimitKeys.network("203.0.113.7")).isEqualTo("203.0.113.7");
        assertThat(RateLimitKeys.forIp("203.0.113.7")).isNotEqualTo(RateLimitKeys.forIp("203.0.113.8"));
        assertThat(RateLimitKeys.network("::ffff:203.0.113.7")).isEqualTo("203.0.113.7");
        assertThat(RateLimitKeys.network(null)).isEqualTo("unknown");
    }

    @Test
    void accountKeysAreCaseInsensitiveAndHashed() {
        String key = RateLimitKeys.forAccount("Lucas@Example.com ");

        assertThat(key).isEqualTo(RateLimitKeys.forAccount("lucas@example.com")).matches("[0-9a-f]{64}");
        assertThat(key).doesNotContain("lucas");
        assertThat(RateLimitKeys.forIp("203.0.113.7")).doesNotContain("203");
    }

    @Test
    void invalidInputStillGetsAKey() {
        assertThat(RateLimitKeys.forAccount(null)).matches("[0-9a-f]{64}");
        assertThat(RateLimitKeys.forAccount("   ")).matches("[0-9a-f]{64}");
    }
}
