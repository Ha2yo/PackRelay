package org.ha2yo.packRelay;

import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ResourcePackSender {
    private static final String CONFIG_ROOT = "resource-packs";

    private final JavaPlugin plugin;
    private final Map<UUID, Set<UUID>> pendingPacks = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> activeSends = new ConcurrentHashMap<>();
    private final Map<UUID, Set<UUID>> sentPacks = new ConcurrentHashMap<>();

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
        UUID sendId = UUID.randomUUID();
        activeSends.put(player.getUniqueId(), sendId);
        pendingPacks.put(player.getUniqueId(), pending);
        Set<UUID> sent = ConcurrentHashMap.newKeySet();
        sent.addAll(pending);
        sentPacks.put(player.getUniqueId(), sent);

        long delay = Math.max(0L, plugin.getConfig().getLong(CONFIG_ROOT + ".send-delay-ticks", 40L));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline() || !sendId.equals(activeSends.get(player.getUniqueId()))) {
                return;
            }
            // 클라이언트가 전체 리소스팩 개수를 인식할 수 있도록 같은 틱에 모두 등록한다.
            for (PackEntry pack : packs) {
                player.addResourcePack(pack.id(), pack.url(), null, pack.prompt(), pack.required());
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
        activeSends.remove(player.getUniqueId());
        sentPacks.remove(player.getUniqueId());
    }

    public void manual(Player player) {
        UUID playerId = player.getUniqueId();
        activeSends.remove(playerId);
        pendingPacks.remove(playerId);

        Set<UUID> packIds = sentPacks.remove(playerId);
        if (packIds == null || packIds.isEmpty()) {
            packIds = ConcurrentHashMap.newKeySet();
            for (PackEntry pack : loadPacks()) {
                packIds.add(pack.id());
            }
        }
        for (UUID packId : packIds) {
            player.removeResourcePack(packId);
        }

        sendManualDownloadMessage(player);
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
        activeSends.remove(player.getUniqueId());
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
            packs.add(new PackEntry(packId(url), url, prompt, required));
        }

        for (String url : plugin.getConfig().getStringList(CONFIG_ROOT + ".urls")) {
            if (!url.isBlank()) {
                packs.add(new PackEntry(packId(url), url, prompt, required));
            }
        }

        return packs;
    }

    private UUID packId(String url) {
        return UUID.nameUUIDFromBytes(("packrelay:" + url).getBytes(StandardCharsets.UTF_8));
    }

    private void runReadyCommand(Player player) {
        String command = plugin.getConfig().getString("ready-command", "");
        if (command == null || command.isBlank()) {
            return;
        }
        String parsedCommand = command.replace("%player%", player.getName());
        plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), parsedCommand);
    }

    private void sendManualDownloadMessage(Player player) {
        List<String> urls = manualDownloadUrls();
        List<String> messages = plugin.getConfig().getStringList("manual-download.message");
        if (messages.isEmpty()) {
            messages = List.of(
                    "자동 리소스팩 다운로드를 중지했습니다.",
                    "아래 링크에서 직접 다운로드한 뒤 리소스팩을 적용해 주세요.",
                    "%urls%"
            );
        }

        String joinedUrls = urls.isEmpty() ? "수동 다운로드 링크가 설정되어 있지 않습니다." : String.join("\n", urls);
        for (String message : messages) {
            if (message == null || message.isBlank()) {
                continue;
            }
            player.sendMessage(message.replace("%player%", player.getName()).replace("%urls%", joinedUrls));
        }
    }

    private List<String> manualDownloadUrls() {
        List<String> urls = plugin.getConfig().getStringList("manual-download.urls").stream()
                .filter(url -> url != null && !url.isBlank())
                .toList();
        if (!urls.isEmpty()) {
            return urls;
        }

        List<String> packUrls = new ArrayList<>();
        for (Map<?, ?> map : plugin.getConfig().getMapList(CONFIG_ROOT + ".packs")) {
            Object urlValue = map.get("url");
            if (urlValue instanceof String url && !url.isBlank()) {
                packUrls.add(url);
            }
        }
        return packUrls;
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

    private record PackEntry(UUID id, String url, String prompt, boolean required) {
    }
}
