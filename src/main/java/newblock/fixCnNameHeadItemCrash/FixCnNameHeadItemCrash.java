package newblock.fixCnNameHeadItemCrash;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class FixCnNameHeadItemCrash extends JavaPlugin {
    private ProtocolManager protocolManager;
    private boolean globalDebug = false;
    private final ConcurrentHashMap<UUID, Boolean> playerDebugMap = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        protocolManager = ProtocolLibrary.getProtocolManager();
        protocolManager.addPacketListener(new PacketAdapter(this,
                PacketType.Play.Server.WINDOW_ITEMS,
                PacketType.Play.Server.SET_SLOT) {
            @Override
            public void onPacketSending(PacketEvent event) {
                UUID uuid = event.getPlayer().getUniqueId();
                boolean debug = globalDebug || Boolean.TRUE.equals(playerDebugMap.get(uuid));
                try {
                    String pktName = event.getPacketType().toString();
                    if (debug) {
                        Bukkit.getLogger().info("[FixCnNameHeadItemCrash] 捕获包: " + pktName +
                                " 玩家: " + event.getPlayer().getName());
                    }
                    if (event.getPacketType() == PacketType.Play.Server.WINDOW_ITEMS) {
                        List<ItemStack> itemList = null;
                        try {
                            itemList = event.getPacket().getItemListModifier().read(0);
                            if (debug) {
                                Bukkit.getLogger().info("[FixCnNameHeadItemCrash] WINDOW_ITEMS: 使用 getItemListModifier 读取，结果 = " +
                                        (itemList == null ? "null" : "size=" + itemList.size()));
                            }
                        } catch (Exception e) {
                            if (debug) {
                                Bukkit.getLogger().info("[FixCnNameHeadItemCrash] WINDOW_ITEMS: List读取失败: " + e.getMessage());
                            }
                        }
                        if (itemList != null) {
                            for (int i = 0; i < itemList.size(); i++) {
                                ItemStack item = itemList.get(i);
                                if (item == null) continue;
                                if (debug) {
                                    Bukkit.getLogger().info("[FixCnNameHeadItemCrash] WINDOW_ITEMS: 槽位 " + i + " 物品: " + item.getType() +
                                            (item.hasItemMeta() && item.getItemMeta().hasDisplayName() ?
                                                    " 名称:\"" + item.getItemMeta().getDisplayName() + "\"" : ""));
                                }
                                if (item.getType() == Material.PLAYER_HEAD) {
                                    ItemMeta meta = item.getItemMeta();
                                    if (!(meta instanceof SkullMeta)) {
                                        if (debug) {
                                            Bukkit.getLogger().info("[FixCnNameHeadItemCrash] 槽位 " + i +
                                                    " 虽为 PLAYER_HEAD 但 meta 不是 SkullMeta, 跳过。");
                                        }
                                        continue;
                                    }
                                    SkullMeta skullMeta = (SkullMeta) meta;
                                    String name = skullMeta.hasDisplayName() ? skullMeta.getDisplayName() : "";
                                    if (debug) {
                                        Bukkit.getLogger().info("[FixCnNameHeadItemCrash] 槽位 " + i + " 头颅 名称: \"" + name + "\"");
                                    }
                                    OfflinePlayer owningPlayer = skullMeta.getOwningPlayer();
                                    String playerName = owningPlayer != null && owningPlayer.getName() != null ? owningPlayer.getName() : "null";
                                    if (debug) {
                                        Bukkit.getLogger().info("[FixCnNameHeadItemCrash] 槽位 " + i + " 拥有者: " + playerName);
                                    }
                                    // 只有头颅有拥有者（profile），且拥有者名称为非英文（中文）时才修改
                                    if (owningPlayer == null || playerName.matches("[\\x00-\\x7F]*")) {
                                        if (debug) {
                                            Bukkit.getLogger().info("[FixCnNameHeadItemCrash] 槽位 " + i + " 跳过: 无拥有者/拥有者名非中文");
                                        }
                                        continue;
                                    }
                                    SkullMeta newMeta = (SkullMeta) skullMeta.clone();
                                    newMeta.setDisplayName(skullMeta.getDisplayName());
                                    newMeta.setOwningPlayer(null);
                                    try {
                                        newMeta.setOwnerProfile(null);
                                    } catch (NoSuchMethodError ignored) {
                                        // older API fallback
                                    }
                                    item.setItemMeta(newMeta);
                                    itemList.set(i, item);
                                    if (debug) {
                                        Bukkit.getLogger().info("[FixCnNameHeadItemCrash] 已替换 中文profile头颅 材质 at 槽位 " + i + " …");
                                    }
                                }
                            }
                            try {
                                event.getPacket().getItemListModifier().write(0, itemList);
                                if (debug) {
                                    Bukkit.getLogger().info("[FixCnNameHeadItemCrash] WINDOW_ITEMS: List 写回 完成");
                                }
                            } catch (Exception e) {
                                Bukkit.getLogger().warning("[FixCnNameHeadItemCrash] WINDOW_ITEMS: List 写回失败: " + e.getMessage());
                            }
                            return;
                        }
                        ItemStack[] items;
                        try {
                            items = event.getPacket().getItemArrayModifier().read(0);
                            if (debug) {
                                Bukkit.getLogger().info("[FixCnNameHeadItemCrash] WINDOW_ITEMS: 使用 getItemArrayModifier 读取，长度 = " + items.length);
                            }
                        } catch (Exception e) {
                            if (debug) {
                                Bukkit.getLogger().info("[FixCnNameHeadItemCrash] WINDOW_ITEMS: 数组读取失败: " + e.getMessage());
                            }
                            return;
                        }
                        if (items == null || items.length == 0) {
                            if (debug) {
                                Bukkit.getLogger().info("[FixCnNameHeadItemCrash] WINDOW_ITEMS: items 数组为 null 或 长度 0。");
                            }
                            return;
                        }
                        for (int i = 0; i < items.length; i++) {
                            ItemStack item = items[i];
                            if (item == null) continue;
                            if (debug) {
                                Bukkit.getLogger().info("[FixCnNameHeadItemCrash] WINDOW_ITEMS: 槽位 " + i + " 物品: " + item.getType() +
                                        (item.hasItemMeta() && item.getItemMeta().hasDisplayName() ?
                                                " 名称:\"" + item.getItemMeta().getDisplayName() + "\"" : ""));
                            }
                            if (item.getType() == Material.PLAYER_HEAD) {
                                ItemMeta meta = item.getItemMeta();
                                if (!(meta instanceof SkullMeta)) {
                                    if (debug) {
                                        Bukkit.getLogger().info("[FixCnNameHeadItemCrash] 槽位 " + i +
                                                " 虽为 PLAYER_HEAD 但 meta 不是 SkullMeta, 跳过。");
                                    }
                                    continue;
                                }
                                SkullMeta skullMeta = (SkullMeta) meta;
                                String name = skullMeta.hasDisplayName() ? skullMeta.getDisplayName() : "";
                                if (debug) {
                                    Bukkit.getLogger().info("[FixCnNameHeadItemCrash] 槽位 " + i + " 头颅 名称: \"" + name + "\"");
                                }
                                OfflinePlayer owningPlayer = skullMeta.getOwningPlayer();
                                String playerName = owningPlayer != null && owningPlayer.getName() != null ? owningPlayer.getName() : "null";
                                if (debug) {
                                    Bukkit.getLogger().info("[FixCnNameHeadItemCrash] 槽位 " + i + " 拥有者: " + playerName);
                                }
                                // 只有头颅有拥有者（profile），且拥有者名称为非英文（中文）时才修改
                                if (owningPlayer == null || playerName.matches("[\\x00-\\x7F]*")) {
                                    if (debug) {
                                        Bukkit.getLogger().info("[FixCnNameHeadItemCrash] 槽位 " + i + " 跳过: 无拥有者/拥有者名非中文");
                                    }
                                    continue;
                                }
                                SkullMeta newMeta = (SkullMeta) skullMeta.clone();
                                newMeta.setDisplayName(skullMeta.getDisplayName());
                                newMeta.setOwningPlayer(null);
                                try {
                                    newMeta.setOwnerProfile(null);
                                } catch (NoSuchMethodError ignored) {
                                }
                                item.setItemMeta(newMeta);
                                items[i] = item;
                                Bukkit.getLogger().info("[FixCnNameHeadItemCrash] 已替换 中文profile头颅 材质 at 槽位 " + i +
                                        " 原名: \"" + name + "\" 玩家: " + event.getPlayer().getName());
                            }
                        }
                        try {
                            event.getPacket().getItemArrayModifier().write(0, items);
                            if (debug) {
                                Bukkit.getLogger().info("[FixCnNameHeadItemCrash] WINDOW_ITEMS: 数组 写回 完成");
                            }
                        } catch (Exception e) {
                            Bukkit.getLogger().warning("[FixCnNameHeadItemCrash] WINDOW_ITEMS: 数组 写回失败: " + e.getMessage());
                        }
                    } else if (event.getPacketType() == PacketType.Play.Server.SET_SLOT) {
                        int slotIndex;
                        try {
                            slotIndex = event.getPacket().getIntegers().read(1);
                        } catch (Exception e) {
                            slotIndex = -1;
                        }
                        ItemStack item;
                        try {
                            item = event.getPacket().getItemModifier().read(0);
                        } catch (Exception e) {
                            if (debug) {
                                Bukkit.getLogger().info("[FixCnNameHeadItemCrash] SET_SLOT: 无法读取 item, 跳过。");
                            }
                            return;
                        }
                        if (item == null) {
                            if (debug) {
                                Bukkit.getLogger().info("[FixCnNameHeadItemCrash] SET_SLOT: 槽位 " + slotIndex + " item 为 null。");
                            }
                            return;
                        }
                        if (debug) {
                            Bukkit.getLogger().info("[FixCnNameHeadItemCrash] SET_SLOT: 槽位 " + slotIndex + " 物品: " + item.getType() +
                                    (item.hasItemMeta() && item.getItemMeta().hasDisplayName() ?
                                            " 名称:\"" + item.getItemMeta().getDisplayName() + "\"" : ""));
                        }
                        if (item.getType() == Material.PLAYER_HEAD) {
                            ItemMeta meta = item.getItemMeta();
                            if (!(meta instanceof SkullMeta)) {
                                if (debug) {
                                    Bukkit.getLogger().info("[FixCnNameHeadItemCrash] SET_SLOT 槽位 " + slotIndex +
                                            " meta 不是 SkullMeta, 跳过。");
                                }
                                return;
                            }
                            SkullMeta skullMeta = (SkullMeta) meta;
                            String name = skullMeta.hasDisplayName() ? skullMeta.getDisplayName() : "";
                            if (debug) {
                                Bukkit.getLogger().info("[FixCnNameHeadItemCrash] SET_SLOT 槽位 " + slotIndex +
                                        " 头颅 名称: \"" + name + "\"");
                            }
                            OfflinePlayer owningPlayer = skullMeta.getOwningPlayer();
                            String playerName = owningPlayer != null && owningPlayer.getName() != null ? owningPlayer.getName() : "null";
                            if (debug) {
                                Bukkit.getLogger().info("[FixCnNameHeadItemCrash] SET_SLOT 槽位 " + slotIndex + " 拥有者: " + playerName);
                            }
                            // 只有头颅有拥有者（profile），且拥有者名称为非英文（中文）时才修改
                            if (owningPlayer == null || playerName.matches("[\\x00-\\x7F]*")) {
                                if (debug) {
                                    Bukkit.getLogger().info("[FixCnNameHeadItemCrash] SET_SLOT 槽位 " + slotIndex + " 跳过: 无拥有者/拥有者名非中文");
                                }
                                return;
                            }
                            SkullMeta newMeta = (SkullMeta) skullMeta.clone();
                            newMeta.setDisplayName(skullMeta.getDisplayName());
                            newMeta.setOwningPlayer(null);
                            try {
                                newMeta.setOwnerProfile(null);
                            } catch (NoSuchMethodError ignored) {
                            }
                            item.setItemMeta(newMeta);
                            try {
                                event.getPacket().getItemModifier().write(0, item);
                                if (debug) {
                                    Bukkit.getLogger().info("[FixCnNameHeadItemCrash] SET_SLOT 已替换 中文profile头颅 材质 at 槽位 " +
                                            slotIndex + " 原名: \"" + name + "\" 玩家: " + event.getPlayer().getName());
                                }
                            } catch (Exception e) {
                                Bukkit.getLogger().warning("[FixCnNameHeadItemCrash] SET_SLOT 写回 item 失败: " + e.getMessage());
                            }
                        }
                    }
                } catch (Exception e) {
                    Bukkit.getLogger().warning("[FixCnNameHeadItemCrash] 捕获未知异常: " + e.getMessage());
                    e.printStackTrace();
                }
            }
        });
        getLogger().info("FixCnNameHeadItemCrash 已启动");
    }

    @Override
    public void onDisable() {
        if (protocolManager != null) {
            protocolManager.removePacketListeners(this);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("fixcnnameheadeitemcrash")) {
            if (args.length >= 1 && args[0].equalsIgnoreCase("debug")) {
                if (sender.hasPermission("fixcnnameheadeitemcrash.debug")) {
                    globalDebug = !globalDebug;
                    sender.sendMessage("§b[FixCnNameHeadItemCrash] §f全局调试模式已 " + (globalDebug ? "§a开启" : "§c关闭"));
                    return true;
                } else {
                    sender.sendMessage("§c你没有权限: fixcnnameheadeitemcrash.debug");
                    return true;
                }
            }
            sender.sendMessage("§e用法: /fixcnnameheadeitemcrash debug");
            return true;
        }
        return false;
    }
}