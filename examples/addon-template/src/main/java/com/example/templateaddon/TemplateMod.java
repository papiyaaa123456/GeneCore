package com.example.templateaddon;

import net.neoforged.fml.common.Mod;

/**
 * Template NeoForge mod entry point. It only calls GeneCoreApi.registerAddon during mod construction;
 * the host GeneCore mod freezes the extension platform on FMLLoadCompleteEvent.
 */
@Mod("templateaddon")
public final class TemplateMod {
    public TemplateMod() {
        TemplateAddon.bootstrap();
    }
}
