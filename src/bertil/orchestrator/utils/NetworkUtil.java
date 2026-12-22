package bertil.orchestrator.utils;

// IP address helpers for the classes that handle the server's address, such as ConfigurationService and WebServerService.
public class NetworkUtil {

    // One number of an IPv4 address, 0 to 255, without leading zeros, which some programs would read as octal
    private static final String IPV4_PART = "(25[0-5]|2[0-4][0-9]|1[0-9][0-9]|[1-9]?[0-9])";

    // Whether the text is exactly one IPv4 address, such as "192.168.1.10"; a host name is not, so no DNS lookup is ever needed.
    public static boolean isIPv4(String text) {
        return text != null && text.matches(IPV4_PART + "(\\." + IPV4_PART + "){3}");
    }

}
