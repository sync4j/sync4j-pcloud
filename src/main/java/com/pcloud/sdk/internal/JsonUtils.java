package com.pcloud.sdk.internal;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonObject;
import com.pcloud.sdk.ApiClient;
import com.pcloud.sdk.RemoteFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.Locale;

/**
 * Utility class for parsing RemoteFile instance compatible with the pCloud sdk.
 */
public class JsonUtils {
    // Thread-safe: files are uploaded in parallel
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss Z", Locale.US);

    private JsonUtils() {
        // Utility class - prevent instantiation
    }

    /**
     * Parses a JSON object containing file metadata into a RealRemoteFile instance.
     *
     * @param jsonObject The JSON object containing the file metadata
     * @param apiClient The ApiClient instance to associate with the file
     * @return A RealRemoteFile instance populated with the metadata
     * @throws UncheckedIOException if parsing fails
     */
    private static RemoteFile parseFile(JsonObject jsonObject, ApiClient apiClient) {
        if (jsonObject == null) {
            throw new IllegalArgumentException("JSON object cannot be null");
        }

        // False positive: java:S2143, java.util.Date is imposed by the pCloud SDK (dates are parsed with java.time).
        // Sonar still reports it: it is a file level issue, which an annotation can't suppress.
        // Create a new Gson instance with the provided ApiClient for this specific conversion
        Gson gson = new GsonBuilder()
                .registerTypeAdapter(RealRemoteFile.class, new RealRemoteFile.InstanceCreator(apiClient))
                .registerTypeAdapter(Date.class, (JsonDeserializer<Date>) (json, typeOfT, context) -> {
                    try {
                        return Date.from(ZonedDateTime.parse(json.getAsString(), DATE_FORMAT).toInstant());
                    } catch (DateTimeParseException e) {
                        throw new UncheckedIOException(new IOException(e));
                    }
                })
                .create();

        return gson.fromJson(jsonObject, RealRemoteFile.class);
    }

    /**
     * Extracts the first file from a JSON response that contains a "metadata" array.
     * This is useful for upload responses where the file is in the "metadata" array.
     *
     * @param jsonObject The JSON object containing the API response
     * @param apiClient The ApiClient instance to associate with the file
     * @return A RealRemoteFile instance for the first file in the metadata array
     * @throws IOException if parsing fails
     */
    public static RemoteFile buildFile(JsonObject jsonObject, ApiClient apiClient) throws IOException {
        if (jsonObject == null || !jsonObject.has("metadata")) {
            throw new IOException("Invalid response: missing 'metadata' field");
        }

        var metadataArray = jsonObject.getAsJsonArray("metadata");
        if (metadataArray.isEmpty()) {
            throw new IOException("No file metadata found in response");
        }

        JsonObject fileJson = metadataArray.get(0).getAsJsonObject();
        try {
            return parseFile(fileJson, apiClient);
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }
}
