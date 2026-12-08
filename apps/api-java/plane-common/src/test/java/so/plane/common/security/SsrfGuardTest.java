/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.common.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import org.junit.jupiter.api.Test;

class SsrfGuardTest {

    @Test
    void blocksLoopbackAndPrivateIpsByDefault() throws Exception {
        SsrfGuard guard = new SsrfGuard("", "plane.so", "");

        assertThatThrownBy(() -> guard.validateAddress(InetAddress.getByName("127.0.0.1")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> guard.validateAddress(InetAddress.getByName("10.0.0.5")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> guard.validateAddress(InetAddress.getByName("169.254.169.254")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> guard.validateAddress(InetAddress.getByName("100.64.0.1")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> guard.validateAddress(InetAddress.getByName("192.168.1.1")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void permitsExplicitlyAllowlistedCidrAndHost() throws Exception {
        SsrfGuard guard = new SsrfGuard("internal-hook.local", "plane.so", "10.0.0.0/8");

        assertThatCode(() -> guard.validateAddress(InetAddress.getByName("10.1.2.3")))
                .doesNotThrowAnyException();
        assertThatCode(() -> guard.validateUrl("https://internal-hook.local/webhook"))
                .doesNotThrowAnyException();
    }

    @Test
    void blocksDisallowedDomainsAndSubdomainsAndNonHttpSchemes() {
        SsrfGuard guard = new SsrfGuard("", "plane.so", "");

        assertThatThrownBy(() -> guard.validateUrl("https://api.plane.so/hook"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> guard.validateUrl("file:///etc/passwd"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
