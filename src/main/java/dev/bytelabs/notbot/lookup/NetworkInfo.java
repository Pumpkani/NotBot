package dev.bytelabs.notbot.lookup;

public record NetworkInfo(String country, String countryCode, String city, String provider, String type, boolean proxy) {

    public boolean hosting() {
        return type.equalsIgnoreCase("Hosting");
    }

    public String location() {
        if (country.isEmpty()) {
            return "Unknown";
        }
        return city.isEmpty() ? country : city + ", " + country;
    }

    public String kind() {
        return proxy ? type.isEmpty() ? "Proxy" : type : type.isEmpty() ? "Unknown type" : type;
    }
}
