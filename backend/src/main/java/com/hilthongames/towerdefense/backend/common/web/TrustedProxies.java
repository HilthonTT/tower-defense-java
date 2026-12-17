
package com.hilthongames.towerdefense.backend.common.web;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Finds the real client address behind a proxy. {@code X-Forwarded-For} counts
 * only when it comes from a trusted
 * proxy, and is read from the right up to the first untrusted address, so a
 * client cannot invent its own.
 * This computer itself is always trusted.
 */
public final class TrustedProxies {
    private static final Pattern IPV4 = Pattern.compile("((25[0-5]|2[0-4]\\d|1?\\d?\\d)(\\.(?!$)|$)){4}");
    private static final Pattern IPV6 = Pattern.compile("[0-9a-fA-F.]*:[0-9a-fA-F:.]*");

    private record Network(byte[] address, int prefix) {
        boolean contains(final byte[] candidate) {
            if (candidate.length != address.length) {
                return false;
            }

            for (int bit = 0; bit < prefix; bit++) {
                int mask = 0x80 >> (bit % 8);
                if ((candidate[bit / 8] & mask) != (address[bit / 8] & mask)) {
                    return false;
                }
            }
            return true;
        }
    }

    private final List<Network> networks = new ArrayList<>();

    /**
     * @param list addresses or ranges such as {@code 10.0.0.0/8}, separated by
     *             commas
     */
    public TrustedProxies(String list) {
        for (String entry : ("127.0.0.0/8,::1," + list).split(",")) {
            if (!entry.isBlank()) {
                networks.add(network(entry.strip()));
            }
        }
    }

    private static Network network(String entry) {
        String[] parts = entry.split("/", 2);
        byte[] address = address(parts[0]);
        if (address != null) {
            try {
                int prefix = parts.length == 1 ? address.length * 8 : Integer.parseInt(parts[1]);
                if (prefix >= 0 && prefix <= address.length * 8) {
                    return new Network(address, prefix);
                }
            } catch (NumberFormatException e) {
                // Falls through to the error below.
            }
        }
        throw new IllegalArgumentException("TRUSTED_PROXIES: '" + entry + "' is not an IP address or range.");
    }

    /** Null when the text is not an IP address. Never asks DNS. */
    private static byte[] address(String text) {
        String literal = text.strip().replaceFirst("%.*$", "");
        if (!IPV4.matcher(literal).matches() && !IPV6.matcher(literal).matches()) {
            return null;
        }
        try {
            return InetAddress.getByName(literal).getAddress();
        } catch (UnknownHostException e) {
            return null;
        }
    }

    public String clientIp(InetAddress peer, List<String> forwardedFor) {
        byte[] client = peer.getAddress();
        String[] hops = forwardedFor == null ? new String[0] : String.join(",", forwardedFor).split(",");
        for (int i = hops.length - 1; i >= 0 && trusts(client); i--) {
            byte[] hop = address(hops[i]);
            if (hop == null) {
                break;
            }
            client = hop;
        }
        try {
            return InetAddress.getByAddress(client).getHostAddress();
        } catch (UnknownHostException e) {
            throw new IllegalStateException(Arrays.toString(client), e);
        }
    }

    private boolean trusts(byte[] address) {
        return networks.stream().anyMatch(network -> network.contains(address));
    }
}