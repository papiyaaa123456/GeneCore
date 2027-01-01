package com.genecore.extension;

import com.genecore.api.Diagnostic;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ExtensionDiagnostics {
    private final List<Diagnostic> entries = new ArrayList<Diagnostic>();

    public synchronized void add(Diagnostic diagnostic) {
        if (diagnostic != null) {
            this.entries.add(diagnostic);
        }
    }

    public synchronized void info(String code, String source, String message) {
        this.add(Diagnostic.info(code, source, message));
    }

    public synchronized void warn(String code, String source, String message) {
        this.add(Diagnostic.warn(code, source, message));
    }

    public synchronized void error(String code, String source, String message) {
        this.add(Diagnostic.error(code, source, message));
    }

    public synchronized List<Diagnostic> all() {
        return Collections.unmodifiableList(new ArrayList<Diagnostic>(this.entries));
    }

    public synchronized List<Diagnostic> errors() {
        ArrayList<Diagnostic> result = new ArrayList<Diagnostic>();
        for (Diagnostic diagnostic : this.entries) {
            if (!diagnostic.isError()) continue;
            result.add(diagnostic);
        }
        return Collections.unmodifiableList(result);
    }

    public synchronized List<Diagnostic> forSource(String source) {
        ArrayList<Diagnostic> result = new ArrayList<Diagnostic>();
        for (Diagnostic diagnostic : this.entries) {
            if (!diagnostic.source().equals(source)) continue;
            result.add(diagnostic);
        }
        return Collections.unmodifiableList(result);
    }

    public synchronized int errorCount() {
        int count = 0;
        for (Diagnostic diagnostic : this.entries) {
            if (!diagnostic.isError()) continue;
            ++count;
        }
        return count;
    }

    public synchronized void clear() {
        this.entries.clear();
    }
}

