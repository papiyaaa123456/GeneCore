package com.genecore.api;

import com.genecore.api.AddonInfo;
import com.genecore.api.ContentOrigin;
import com.genecore.api.ContentType;
import com.genecore.api.Diagnostic;
import java.util.List;
import java.util.Optional;

public interface ContentQuery {
    public List<AddonInfo> addons();

    public Optional<AddonInfo> addon(String var1);

    public List<String> ids(ContentType var1);

    public int count(ContentType var1);

    public boolean contains(ContentType var1, String var2);

    public Optional<ContentOrigin> originOf(ContentType var1, String var2);

    public List<Diagnostic> diagnostics();

    public List<String> tags();

    public List<String> tagsFor(String var1);
}

