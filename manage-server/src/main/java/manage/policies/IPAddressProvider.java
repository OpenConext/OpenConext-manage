package manage.policies;

import lombok.SneakyThrows;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.regex.Pattern;

public class IPAddressProvider {

    private static final Pattern IPV4_PATTERN =
        Pattern.compile("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$");
    private static final Pattern IPV6_CHARACTERS_PATTERN = Pattern.compile("^[0-9a-fA-F:.]+$");

    private IPAddressProvider() {
    }

    /**
     * Validates an IP address literal (never resolves hostnames) and the network prefix for that IP version
     */
    public static boolean isValidCidrNotation(String ipAddress, Integer networkPrefix) {
        if (ipAddress == null || networkPrefix == null) {
            return false;
        }
        String trimmed = ipAddress.trim();
        if (IPV4_PATTERN.matcher(trimmed).matches()) {
            return networkPrefix >= 0 && networkPrefix <= 32;
        }
        if (!trimmed.contains(":") || !IPV6_CHARACTERS_PATTERN.matcher(trimmed).matches()) {
            return false;
        }
        try {
            //A string containing ':' is parsed as an IPv6 literal, no DNS lookup is done
            InetAddress.getByName(trimmed);
        } catch (UnknownHostException e) {
            return false;
        }
        return networkPrefix >= 0 && networkPrefix <= 128;
    }

    @SneakyThrows
    public static IPInfo getIpInfo(String ipAddress, Integer networkPrefix) {
        InetAddress address = InetAddress.getByName(ipAddress);
        boolean isIpv4 = address instanceof Inet4Address;
        if (networkPrefix == null) {
            networkPrefix = isIpv4 ? 24 : 64;
        }
        CIDRUtils cidrUtils = new CIDRUtils(ipAddress.concat("/").concat(networkPrefix.toString()));
        int byteSize = isIpv4 ? 32 : 128;
        double capacity = Math.pow(2, byteSize - networkPrefix);
        return new IPInfo(cidrUtils.getNetworkAddress(), cidrUtils.getBroadcastAddress(), capacity, isIpv4, networkPrefix);
    }

}
