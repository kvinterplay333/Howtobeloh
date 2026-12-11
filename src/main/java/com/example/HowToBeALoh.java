package com.example;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;

public class HowToBeALoh implements ClientModInitializer {
    public static final String MOD_ID = "how-to-be-a-loh";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static final int LIMIT = 7630;
    private static final String[] ROOT = "Al Be Ce Da El Fi Ga Ha Ir Ja Ka Lu Mi No Or Pi Qu Ra Se Ta Ur Ve Wa Xe Yo Ze".split(" ");
    private static final String[] MID = "br ca de fi gl ha is jo ke lo ma ne or pa qu ri st tu".split(" ");
    private static final String[] END = "aia bor cis dun ela fen gis hal ion jor kal len mir nis oth pur ryn".split(" ");
    private static final Set<String> ALLOWED = new HashSet<>();
    static {
        for (int i = 0; i < LIMIT; i++) ALLOWED.add(name(i) + ".jar");
    }
    private final AtomicBoolean busy = new AtomicBoolean();
    private final Path game = FabricLoader.getInstance().getGameDir();
    private final Path mods = game.resolve("mods");
    private final Path manifest = game.resolve(".htbal-test-manifest.tsv");

    @Override
    public void onInitializeClient() {
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            String[] parts = message.trim().split("\\s+");
            boolean create = parts[0].equalsIgnoreCase(".create");
            boolean clean = parts[0].equalsIgnoreCase(".clean");
            if (!create && !clean) return true;
            if (!Boolean.getBoolean("htbal.testProfile") || !Minecraft.getInstance().hasSingleplayerServer()) {
                tell("Use an isolated test profile with -Dhtbal.testProfile=true in singleplayer.");
                return false;
            }
            if (clean && (parts.length != 2 || !parts[1].equalsIgnoreCase("mods"))) {
                tell("Usage: .Clean mods");
                return false;
            }
            int amount = 0;
            if (create) {
                try {
                    if (parts.length != 2) throw new NumberFormatException();
                    amount = Integer.parseInt(parts[1]);
                    if (amount < 1 || amount > LIMIT) throw new NumberFormatException();
                } catch (NumberFormatException e) {
                    tell("Usage: .create <1-7630>");
                    return false;
                }
            }
            if (!busy.compareAndSet(false, true)) {
                tell("A test operation is already running.");
                return false;
            }
            final int count = amount;
            Thread worker = new Thread(() -> {
                try {
                    checkPaths();
                    if (clean) cleanFixtures();
                    else createFixtures(count);
                } catch (IOException | RuntimeException e) {
                    LOGGER.error("Fixture operation failed", e);
                    tell("Operation failed. Check the game log.");
                } finally {
                    busy.set(false);
                }
            }, "htbal-test-fixtures");
            worker.start();
            return false;
        });
    }

    private static void tell(String message) {
        LOGGER.info("{}", message);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) mc.player.displayClientMessage(Component.literal("[HTBAL] " + message), false);
        });
    }

    private void checkPaths() throws IOException {
        if (Files.isSymbolicLink(mods) || Files.isSymbolicLink(manifest))
            throw new IOException("Symbolic links are not supported");
        Files.createDirectories(mods);
        if (Files.exists(manifest, LinkOption.NOFOLLOW_LINKS)
                && !Files.isRegularFile(manifest, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Invalid test manifest");
    }

    private static String name(int i) {
        return ROOT[i % ROOT.length] + MID[(i / ROOT.length) % MID.length]
            + END[i / (ROOT.length * MID.length)];
    }

    private static String hash(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] archive(String name, int padding) throws IOException {
        String id = "htbal_test_" + name.toLowerCase(Locale.ROOT);
        String json = "{\"schemaVersion\":1,\"id\":\"" + id
            + "\",\"version\":\"1.0.0\",\"name\":\"" + name
            + "\",\"description\":\"Local test fixture\",\"environment\":\"client\"}";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            stored(zip, "fabric.mod.json", json.getBytes(StandardCharsets.UTF_8));
            stored(zip, "padding.bin", new byte[padding]);
        }
        return out.toByteArray();
    }

    private static void stored(ZipOutputStream zip, String path, byte[] bytes) throws IOException {
        ZipEntry entry = new ZipEntry(path);
        entry.setTimeLocal(java.time.LocalDateTime.of(2000, 1, 1, 0, 0));
        entry.setMethod(ZipEntry.STORED);
        entry.setSize(bytes.length);
        entry.setCompressedSize(bytes.length);
        CRC32 crc = new CRC32();
        crc.update(bytes);
        entry.setCrc(crc.getValue());
        zip.putNextEntry(entry);
        zip.write(bytes);
        zip.closeEntry();
    }

    private void createFixtures(int count) throws IOException {
        int created = 0;
        Random random = new Random();
        for (int i = 0; i < LIMIT && created < count; i++) {
            String name = name(i);
            String filename = name + ".jar";
            Path dest = mods.resolve(filename);
            if (Files.exists(dest, LinkOption.NOFOLLOW_LINKS)) continue;
            int target = (1 + random.nextInt(99)) * 1024;
            int overhead = archive(name, 0).length;
            byte[] data = archive(name, Math.max(0, target - overhead));
            Path temp = Files.createTempFile(mods, ".htbal-", ".tmp");
            try {
                Files.write(temp, data);
                Files.move(temp, dest);
                try {
                    Files.writeString(manifest, filename + "\t" + hash(data) + "\n",
                        StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                } catch (IOException e) {
                    if (Files.isRegularFile(dest, LinkOption.NOFOLLOW_LINKS)
                            && hash(data).equals(hash(Files.readAllBytes(dest)))) Files.delete(dest);
                    throw e;
                }
                created++;
            } finally {
                Files.deleteIfExists(temp);
            }
        }
        tell("Created " + created + " of " + count + " test mods. Restart Minecraft. Maximum total: " + LIMIT);
    }

    private void cleanFixtures() throws IOException {
        if (!Files.exists(manifest, LinkOption.NOFOLLOW_LINKS)) {
            tell("No tracked test mods.");
            return;
        }
        int removed = 0, skipped = 0;
        List<String> remaining = new ArrayList<>();
        for (String line : Files.readAllLines(manifest, StandardCharsets.UTF_8)) {
            String[] parts = line.split("\t", -1);
            if (parts.length != 2 || !ALLOWED.contains(parts[0]) || !parts[1].matches("[0-9a-f]{64}")) {
                remaining.add(line);
                skipped++;
                continue;
            }
            Path dest = mods.resolve(parts[0]);
            if (!Files.exists(dest, LinkOption.NOFOLLOW_LINKS)) continue;
            try {
                if (!Files.isRegularFile(dest, LinkOption.NOFOLLOW_LINKS)
                        || Files.size(dest) > 102400
                        || !parts[1].equals(hash(Files.readAllBytes(dest)))) {
                    remaining.add(line);
                    skipped++;
                    continue;
                }
                Files.delete(dest);
                removed++;
            } catch (IOException e) {
                remaining.add(line);
                skipped++;
                LOGGER.warn("Could not remove {}", dest, e);
            }
        }
        Path temp = Files.createTempFile(game, ".htbal-manifest-", ".tmp");
        try {
            Files.write(temp, remaining, StandardCharsets.UTF_8);
            try {
                Files.move(temp, manifest, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, manifest, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        tell("Removed " + removed + " test mods; skipped " + skipped + ". Restart Minecraft.");
    }
}
