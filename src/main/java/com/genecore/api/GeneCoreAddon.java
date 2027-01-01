package com.genecore.api;

import com.genecore.api.AddonContext;

public interface GeneCoreAddon {
    public void register(AddonContext var1);

    default public void ready(AddonContext context) {
    }
}

