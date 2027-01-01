package com.genecore.api;

import com.genecore.api.ValidationResult;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Optional;

public interface DataService {
    public <T> ValidationResult put(String var1, String var2, T var3);

    public <T> Optional<T> get(String var1, String var2);

    public boolean remove(String var1, String var2);

    public List<String> keys(String var1);

    public Optional<Integer> storedVersion(String var1, String var2);

    public JsonObject exportData();

    public ImportResult importData(JsonObject var1);

    public record ImportResult(int loaded, int migrated, int skipped, List<String> errors) {
        public ImportResult {
            errors = errors == null ? List.of() : List.copyOf(errors);
        }
    }
}

