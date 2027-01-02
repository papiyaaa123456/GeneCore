package com.genecore.genecore;

import java.util.function.Consumer;

/** Package bridge exposing SampleExtractionLogic's package-visible original-supplier observer to tests. */
public final class Stage05SampleExtractionTestSupport {
    private Stage05SampleExtractionTestSupport() {
    }

    public static void setOriginalInvocationObserver(Consumer<String> observer) {
        SampleExtractionLogic.setOriginalInvocationObserverForTests(observer);
    }
}
