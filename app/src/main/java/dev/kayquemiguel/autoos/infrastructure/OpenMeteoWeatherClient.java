package dev.kayquemiguel.autoos.infrastructure;

import dev.kayquemiguel.autoos.domain.WeatherCondition;
import dev.kayquemiguel.autoos.domain.WeatherSnapshot;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

import java.net.URL;
import java.net.HttpURLConnection;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class OpenMeteoWeatherClient {

    public WeatherSnapshot fetch(
            double latitude,
            double longitude
    ) throws IOException, JSONException {

        if (Double.isNaN(latitude)
                || Double.isNaN(longitude)
                || latitude < -90
                || latitude > 90
                || longitude < -180
                || longitude > 180) {
            throw new IllegalArgumentException(
                    "Invalid coordinates"
            );
        }

        String endpoint = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast"
                        + "?latitude=%.5f&longitude=%.5f"
                        + "&current=temperature_2m,weather_code"
                        + "&temperature_unit=celsius"
                        + "&timezone=auto"
                        + "&forecast_days=1",
                latitude,
                longitude
        );

        HttpURLConnection connection =
                (HttpURLConnection) new URL(endpoint)
                        .openConnection();

        connection.setRequestMethod("GET");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(10000);
        connection.setInstanceFollowRedirects(false);

        try {
            if (connection.getResponseCode() != 200) {
                throw new IOException(
                        "Weather API request failed"
                );
            }

            StringBuilder response = new StringBuilder();

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                            connection.getInputStream(),
                            StandardCharsets.UTF_8
                    )
            )) {
                String line;

                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
            }

            JSONObject current = new JSONObject(
                    response.toString()
            ).getJSONObject("current");

            return new WeatherSnapshot(
                    current.getDouble("temperature_2m"),
                    WeatherCondition.fromCode(
                            current.getInt("weather_code")
                    ),
                    current.getString("time")
            );

        } finally {
            connection.disconnect();
        }
    }
}
