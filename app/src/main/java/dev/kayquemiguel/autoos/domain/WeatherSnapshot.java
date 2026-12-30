package dev.kayquemiguel.autoos.domain;

public final class WeatherSnapshot {

    private final double temperature;
    private final WeatherCondition condition;
    private final String observationTime;

    public WeatherSnapshot(
            double temperature,
            WeatherCondition condition,
            String observationTime
    ) {
        if (Double.isNaN(temperature)
                || Double.isInfinite(temperature)) {
            throw new IllegalArgumentException(
                    "Invalid temperature"
            );
        }

        this.temperature = temperature;
        this.condition = condition;
        this.observationTime = observationTime;
    }

    public double getTemperature() {
        return temperature;
    }

    public WeatherCondition getCondition() {
        return condition;
    }

    public String getObservationTime() {
        return observationTime;
    }
}
