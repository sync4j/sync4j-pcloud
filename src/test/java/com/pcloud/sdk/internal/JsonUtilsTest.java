package com.pcloud.sdk.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.pcloud.sdk.ApiClient;
import com.pcloud.sdk.RemoteFile;

class JsonUtilsTest {
    private final ApiClient apiClient = mock(ApiClient.class);

    private static JsonObject response(String created, String modified) {
        return JsonParser.parseString("{\"metadata\":[{\"name\":\"a.txt\",\"isfolder\":false,\"fileid\":1,"
                + "\"created\":\"" + created + "\",\"modified\":\"" + modified + "\"}]}").getAsJsonObject();
    }

    @Test
    void testDates() throws IOException {
        RemoteFile file = JsonUtils.buildFile(response("Thu, 19 Sep 2013 07:31:46 +0000", "Thu, 5 Sep 2013 09:31:46 +0200"), apiClient);
        assertEquals(Instant.parse("2013-09-19T07:31:46Z"), file.created().toInstant());
        assertEquals(Instant.parse("2013-09-05T07:31:46Z"), file.lastModified().toInstant());
    }

    @Test
    void testInvalidDate() {
        JsonObject json = response("not a date", "not a date");
        assertThrows(IOException.class, () -> JsonUtils.buildFile(json, apiClient));
    }

    /** Files are uploaded in parallel by the synchronization, so the dates must be parsed correctly by concurrent threads. */
    @Test
    void testConcurrentParsing() throws InterruptedException, ExecutionException {
        final DateTimeFormatter format = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US);
        final List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < 2000; i++) {
            final OffsetDateTime date = OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC).plusHours(i * 997L);
            final JsonObject json = response(format.format(date), format.format(date));
            tasks.add(() -> {
                assertEquals(date.toInstant(), JsonUtils.buildFile(json, apiClient).lastModified().toInstant());
                return null;
            });
        }
        final ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            for (Future<Void> result : executor.invokeAll(tasks)) {
                result.get();
            }
        } finally {
            executor.shutdownNow();
        }
    }
}
