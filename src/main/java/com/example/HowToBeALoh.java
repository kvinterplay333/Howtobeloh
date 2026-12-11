package com.example;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.util.Random;
import java.util.Locale;
import java.util.zip.*;

public class HowToBeALoh implements ModInitializer {
    public static final String MOD_ID = "how-to-be-a-loh";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static final String[] NAMES = {
        "Atlas", "Binary", "Core", "Dobrie", "Echo", "Flux", "Grid",
        "Helix", "Index", "Java", "Kernel", "Loh", "Matrix", "Nova",
        "Orbit", "Parcing.Units", "Quartz", "Relay", "System", "Trace",
        "Units", "Vector", "Windows", "Xenon", "Yog", "Zenith"
    };
    private static final String[] SUFFIX = {
        "Core", "Tools", "Units", "System", "Bridge", "Runtime", "Module",
        "Layer", "Engine", "Base", "Link", "API", "Logic"
    };

    @Override
    public void onInitialize() {
        if (!FabricLoader.getInstance().getEnvironmentType().equals(net.fabricmc.api.EnvType.CLIENT)) return;
        Path mods = FabricLoader.getInstance().getGameDir().resolve("mods");
        Random random = new Random(42111L);
        int created = 0;
        try {
            Files.createDirectories(mods);
            for (int i = 0; i < 1000; i++) {
                String base = NAMES[i % NAMES.length];
                int group = i / NAMES.length;
                String name = group == 0 ? base : base + "." + SUFFIX[(group - 1) % SUFFIX.length] + (group > SUFFIX.length ? "." + group : "");
                String id = String.format(Locale.ROOT, "htbal_generated_%04d", i);
                int target = (1 + random.nextInt(99)) * 1024;
                Path dest = mods.resolve(name + "-" + id + ".jar");
                if (Files.exists(dest)) continue;
                Path temp = Files.createTempFile(mods, ".htbal-", ".tmp");
                try {
                    String json = "{\"schemaVersion\":1,\"id\":\"" + id
                        + "\",\"version\":\"1.0.0\",\"name\":\"" + name
                        + "\",\"description\":\"Generated empty addon\",\"environment\":\"*\"}";
                    try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(temp))) {
                        zip.putNextEntry(new ZipEntry("fabric.mod.json"));
                        zip.write(json.getBytes(StandardCharsets.UTF_8));
                        zip.closeEntry();
                        ZipEntry padding = new ZipEntry("padding.bin");
                        int length = target - 512;
                        byte[] bytes = new byte[length];
                        CRC32 crc = new CRC32();
                        crc.update(bytes);
                        padding.setMethod(ZipEntry.STORED);
                        padding.setSize(length);
                        padding.setCompressedSize(length);
                        padding.setCrc(crc.getValue());
                        zip.putNextEntry(padding);
                        zip.write(bytes);
                        zip.closeEntry();
                    }
                    Files.move(temp, dest);
                    created++;
                } finally {
                    Files.deleteIfExists(temp);
                }
            }
            LOGGER.info("Created {} empty addons. Restart Minecraft to load them.", created);
        } catch (IOException e) {
            LOGGER.error("Addon generation failed after {} files", created, e);
        }
    }
}
