package dev.kayquemiguel.autoos.domain;

public enum WeatherCondition {

    CLEAR("Céu limpo"),
    PARTLY_CLOUDY("Parcialmente nublado"),
    CLOUDY("Nublado"),
    FOG("Neblina"),
    DRIZZLE("Garoa"),
    RAIN("Chuva"),
    SNOW("Neve"),
    STORM("Tempestade"),
    UNKNOWN("Condição indisponível");

    private final String description;

    WeatherCondition(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    public static WeatherCondition fromCode(int code) {

        switch (code) {
            case 0:
                return CLEAR;
            case 1:
            case 2:
                return PARTLY_CLOUDY;
            case 3:
                return CLOUDY;
            case 45:
            case 48:
                return FOG;
            case 51:
            case 53:
            case 55:
            case 56:
            case 57:
                return DRIZZLE;
            case 61:
            case 63:
            case 65:
            case 66:
            case 67:
            case 80:
            case 81:
            case 82:
                return RAIN;
            case 71:
            case 73:
            case 75:
            case 77:
            case 85:
            case 86:
                return SNOW;
            case 95:
            case 96:
            case 97:
            case 99:
                return STORM;
            default:
                return UNKNOWN;
        }
    }
}
