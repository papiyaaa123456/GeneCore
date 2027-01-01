package com.genecore.api;

import com.genecore.api.ConfigEntryView;
import com.genecore.api.Diagnostic;
import com.genecore.api.ValidationResult;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Optional;

public interface ConfigQuery {
    public List<ConfigEntryView> all();

    public List<ConfigEntryView> search(String var1);

    public Optional<ConfigEntryView> find(String var1);

    public ValidationResult setValue(String var1, String var2);

    public ValidationResult resetValue(String var1);

    public List<Diagnostic> conflicts();

    public List<Diagnostic> validateAll();

    public JsonObject exportValues();

    public int importValues(JsonObject var1);
}

