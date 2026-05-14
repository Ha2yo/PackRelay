package org.ha2yo.packRelay;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

public final class PackRelayListener implements Listener {
    private final ResourcePackSender resourcePackSender;

    public PackRelayListener(ResourcePackSender resourcePackSender) {
        this.resourcePackSender = resourcePackSender;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        // 접속 직후 설정된 리소스팩 목록을 순차적으로 전송한다.
        resourcePackSender.sendTo(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        resourcePackSender.clear(event.getPlayer());
    }

    @EventHandler
    public void onResourcePackStatus(PlayerResourcePackStatusEvent event) {
        // 성공 상태는 완료 체크에 쓰고, 실패 상태는 운영자에게 알린다.
        resourcePackSender.handleStatus(event);
    }
}
