package reminders;

/** The server part of a character's file name. No game classes here. */
final class Address {

    private Address() {
    }

    static String key(String ip, String serverName) {
        String s = ip == null ? "" : ip.trim().toLowerCase(java.util.Locale.ROOT);
        boolean home = s.isEmpty() || s.equals("localhost") || s.contains(":")
                || s.matches("(127|10|169\\.254|192\\.168|172\\.(1[6-9]|2\\d|3[01]))\\..*");
        return home ? serverName : s;
    }
}
