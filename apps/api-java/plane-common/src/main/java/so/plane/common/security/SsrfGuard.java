/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.common.security;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Ports Plane's SSRF protection for outgoing webhooks and link unfurling: blocks private/loopback/
 * link-local/unspecified/multicast IPs unless explicitly allowlisted, and blocks disallowed domains.
 */
@Component
public class SsrfGuard {

    private final Set<String> allowedHosts;
    private final Set<String> disallowedDomains;
    private final List<CidrBlock> allowedCidrs;

    public SsrfGuard(
            @Value("${plane.security.webhook-allowed-hosts:}") String allowedHostsCsv,
            @Value("${plane.security.webhook-disallowed-domains:}") String disallowedDomainsCsv,
            @Value("${plane.security.webhook-allowed-ips:}") String allowedIpsCsv) {
        this.allowedHosts = parseDomainSet(allowedHostsCsv);
        this.disallowedDomains = parseDomainSet(disallowedDomainsCsv);
        this.allowedCidrs = parseCidrs(allowedIpsCsv);
    }

    public void validateUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("URL must not be empty");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid URL syntax", e);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new IllegalArgumentException("Only http and https URLs are permitted");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("URL host is missing");
        }
        String normalizedHost = host.replaceAll("\\.+$", "").toLowerCase(Locale.ROOT);
        for (String blocked : disallowedDomains) {
            if (normalizedHost.equals(blocked) || normalizedHost.endsWith("." + blocked)) {
                throw new IllegalArgumentException("Host is disallowed: " + normalizedHost);
            }
        }
        if (allowedHosts.contains(normalizedHost)) {
            return;
        }
        try {
            InetAddress[] addresses = InetAddress.getAllByName(normalizedHost);
            for (InetAddress address : addresses) {
                validateAddress(address);
            }
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException("Unable to resolve host: " + normalizedHost, e);
        }
    }

    public void validateAddress(InetAddress address) {
        if (isExplicitlyAllowed(address)) {
            return;
        }
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()
                || isCgnatOrUniqueLocal(address)) {
            throw new IllegalArgumentException(
                    "Target IP address is in a restricted range: " + address.getHostAddress());
        }
    }

    private boolean isExplicitlyAllowed(InetAddress address) {
        return allowedCidrs.stream().anyMatch(cidr -> cidr.contains(address));
    }

    private static boolean isCgnatOrUniqueLocal(InetAddress address) {
        byte[] bytes = address.getAddress();
        if (bytes.length == 4) {
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;
            // 100.64.0.0/10 (RFC 6598 CGNAT) or 0.0.0.0/8
            return (b0 == 100 && (b1 & 0xC0) == 64) || b0 == 0;
        }
        if (bytes.length == 16) {
            // fc00::/7 Unique Local IPv6
            return (bytes[0] & 0xFE) == 0xFC;
        }
        return false;
    }

    private static Set<String> parseDomainSet(String csv) {
        if (csv == null || csv.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(csv.split(","))
                .map(s -> s.trim().replaceAll("\\.+$", "").toLowerCase(Locale.ROOT))
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    private static List<CidrBlock> parseCidrs(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(CidrBlock::parse)
                .filter(b -> b != null)
                .toList();
    }

    private record CidrBlock(byte[] networkBytes, int prefixLength) {
        static CidrBlock parse(String raw) {
            try {
                String[] parts = raw.split("/", 2);
                InetAddress addr = InetAddress.getByName(parts[0]);
                byte[] bytes = addr.getAddress();
                int prefix = parts.length == 2 ? Integer.parseInt(parts[1]) : bytes.length * 8;
                return new CidrBlock(bytes, prefix);
            } catch (Exception e) {
                return null;
            }
        }

        boolean contains(InetAddress address) {
            byte[] target = address.getAddress();
            if (target.length != networkBytes.length) {
                return false;
            }
            int fullBytes = prefixLength / 8;
            int remainingBits = prefixLength % 8;
            for (int i = 0; i < fullBytes; i++) {
                if (target[i] != networkBytes[i]) {
                    return false;
                }
            }
            if (remainingBits > 0) {
                int mask = (0xFF << (8 - remainingBits)) & 0xFF;
                return (target[fullBytes] & mask) == (networkBytes[fullBytes] & mask);
            }
            return true;
        }
    }
}
