package manage.policies;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IPAddressProviderTest {

    @Test
    void validCidrNotations() {
        assertTrue(IPAddressProvider.isValidCidrNotation("192.168.1.0", 24));
        assertTrue(IPAddressProvider.isValidCidrNotation("10.0.0.1", 32));
        assertTrue(IPAddressProvider.isValidCidrNotation("2001:db8::", 64));
        assertTrue(IPAddressProvider.isValidCidrNotation("::1", 128));
    }

    @Test
    void invalidCidrNotations() {
        assertFalse(IPAddressProvider.isValidCidrNotation(null, 24));
        assertFalse(IPAddressProvider.isValidCidrNotation("192.168.1.0", null));
        assertFalse(IPAddressProvider.isValidCidrNotation("", 24));
        assertFalse(IPAddressProvider.isValidCidrNotation("localhost", 24));
        assertFalse(IPAddressProvider.isValidCidrNotation("example.com", 24));
        assertFalse(IPAddressProvider.isValidCidrNotation("256.1.1.1", 24));
        assertFalse(IPAddressProvider.isValidCidrNotation("192.168.1.0", 33));
        assertFalse(IPAddressProvider.isValidCidrNotation("192.168.1.0", -1));
        assertFalse(IPAddressProvider.isValidCidrNotation("2001:db8::", 129));
        assertFalse(IPAddressProvider.isValidCidrNotation("2001:zz8::", 64));
    }
}
