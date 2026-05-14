package org.ha2yo.packRelay;

import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ResourcePackSender {
    private static final String SPLIT_PACK_FOLDER = "resourcepack-parts";
    private static final String CONFIG_ROOT = "resource-packs";

    private final JavaPlugin plugin;
    private final Map<UUID, Set<UUID>> pendingPacks = new ConcurrentHashMap<>();

    public ResourcePackSender(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void sendTo(Player player) {
        if (!plugin.getConfig().getBoolean(CONFIG_ROOT + ".enabled", false)) {
            runReadyCommand(player);
            return;
        }

        // 전송 시점마다 config를 다시 읽어서, 서버 재시작 없이 설정 변경을 반영하기 쉽게 한다.
        List<PackEntry> packs = loadPacks();
        if (packs.isEmpty()) {
            if (player.isOp()) {
                player.sendMessage("PackRelay is enabled, but no pack URLs are configured.");
            }
            runReadyCommand(player);
            return;
        }

        sendStartMessage(player);
        Set<UUID> pending = ConcurrentHashMap.newKeySet();
        for (PackEntry pack : packs) {
            pending.add(pack.id());
        }
        pendingPacks.put(player.getUniqueId(), pending);

        long delay = Math.max(0L, plugin.getConfig().getLong(CONFIG_ROOT + ".send-delay-ticks", 40L));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            // 여러 팩을 같은 틱에 한꺼번에 보내지 않도록 짧은 간격을 둔다.
            for (int index = 0; index < packs.size(); index++) {
                PackEntry pack = packs.get(index);
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) {
                        player.addResourcePack(pack.id(), pack.url(), pack.sha1(), pack.prompt(), pack.required());
                    }
                }, index * 10L);
            }
        }, delay);
    }

    public void handleStatus(PlayerResourcePackStatusEvent event) {
        PlayerResourcePackStatusEvent.Status status = event.getStatus();
        if (status == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) {
            markLoaded(event.getPlayer(), event.getID());
            return;
        }

        if (status != PlayerResourcePackStatusEvent.Status.DECLINED
                && status != PlayerResourcePackStatusEvent.Status.FAILED_DOWNLOAD
                && status != PlayerResourcePackStatusEvent.Status.INVALID_URL
                && status != PlayerResourcePackStatusEvent.Status.FAILED_RELOAD) {
            return;
        }

        notifyFailure(event.getPlayer(), status.name());
    }

    public void clear(Player player) {
        pendingPacks.remove(player.getUniqueId());
    }

    private void markLoaded(Player player, UUID packId) {
        Set<UUID> pending = pendingPacks.get(player.getUniqueId());
        if (pending == null) {
            return;
        }
        pending.remove(packId);
        if (!pending.isEmpty()) {
            return;
        }

        pendingPacks.remove(player.getUniqueId());
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                runReadyCommand(player);
            }
        });
    }

    private void notifyFailure(Player player, String statusName) {
        if (player.isOp()) {
            player.sendMessage("PackRelay resource pack failed: " + statusName);
        }
    }

    private List<PackEntry> loadPacks() {
        boolean required = plugin.getConfig().getBoolean(CONFIG_ROOT + ".required", true);
        String prompt = plugin.getConfig().getString(CONFIG_ROOT + ".prompt", null);
        List<PackEntry> packs = new ArrayList<>();

        for (Map<?, ?> map : plugin.getConfig().getMapList(CONFIG_ROOT + ".packs")) {
            Object urlValue = map.get("url");
            if (!(urlValue instanceof String url) || url.isBlank()) {
                continue;
            }
            String sha1 = map.get("sha1") instanceof String value ? value : "";
            packs.add(new PackEntry(packId(url), url, sha1Bytes(url, sha1), prompt, required));
        }

        for (String url : plugin.getConfig().getStringList(CONFIG_ROOT + ".urls")) {
            if (!url.isBlank()) {
                packs.add(new PackEntry(packId(url), url, sha1Bytes(url, ""), prompt, required));
            }
        }

        return packs;
    }

    private UUID packId(String url) {
        return UUID.nameUUIDFromBytes(("packrelay:" + url).getBytes(StandardCharsets.UTF_8));
    }

    private byte[] sha1Bytes(String url, String configuredSha1) {
        String normalized = configuredSha1 == null ? "" : configuredSha1.replace(" ", "").toLowerCase(Locale.ROOT);
        if (normalized.length() == 40) {
            try {
                return HexFormat.of().parseHex(normalized);
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Invalid PackRelay resource pack sha1 for " + url + ": " + configuredSha1);
            }
        } else if (!normalized.isBlank()) {
            plugin.getLogger().warning("PackRelay resource pack sha1 must be 40 hex characters: " + url);
        }

        // sha1이 비어 있으면 서버의 resourcepack-parts 폴더에 있는 같은 파일명으로 자동 계산을 시도한다.
        return localPackFile(url)
                .flatMap(this::sha1OfFile)
                .orElse(null);
    }

    private Optional<File> localPackFile(String url) {
        String fileName = fileNameFromUrl(url);
        if (fileName.isBlank()) {
            return Optional.empty();
        }
        File file = new File(resourcePackPartsFolder(), fileName);
        return file.isFile() ? Optional.of(file) : Optional.empty();
    }

    private String fileNameFromUrl(String url) {
        try {
            String path = URI.create(url).getPath();
            int slash = path.lastIndexOf('/');
            return slash >= 0 ? path.substring(slash + 1) : path;
        } catch (IllegalArgumentException exception) {
            return "";
        }
    }

    private Optional<byte[]> sha1OfFile(File file) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            try (InputStream inputStream = Files.newInputStream(file.toPath())) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = inputStream.read(buffer)) >= 0) {
                    digest.update(buffer, 0, read);
                }
            }
            return Optional.of(digest.digest());
        } catch (IOException | NoSuchAlgorithmException exception) {
            plugin.getLogger().warning("Cannot calculate PackRelay resource pack sha1 for " + file.getName() + ": " + exception.getMessage());
            return Optional.empty();
        }
    }

    private File resourcePackPartsFolder() {
        File pluginsFolder = plugin.getDataFolder().getParentFile();
        if (pluginsFolder == null || pluginsFolder.getParentFile() == null) {
            return new File(plugin.getDataFolder(), SPLIT_PACK_FOLDER);
        }
        return new File(pluginsFolder.getParentFile(), SPLIT_PACK_FOLDER);
    }

    private void runReadyCommand(Player player) {
        String command = plugin.getConfig().getString("ready-command", "");
        if (command == null || command.isBlank()) {
            return;
        }
        String parsedCommand = command.replace("%player%", player.getName());
        plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), parsedCommand);
    }

    private void sendStartMessage(Player player) {
        String message = plugin.getConfig().getString("messages.start", "");
        if (message == null || message.isBlank()) {
            return;
        }
        long delay = Math.max(0L, plugin.getConfig().getLong("messages.start-delay-ticks", 60L));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                player.sendMessage(message);
            }
        }, delay);
    }

    private record PackEntry(UUID id, String url, byte[] sha1, String prompt, boolean required) {
    }
}
