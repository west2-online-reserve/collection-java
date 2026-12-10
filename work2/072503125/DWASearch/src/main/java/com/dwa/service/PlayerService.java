package com.dwa.service;

import com.dwa.model.Player;

import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class PlayerService {

    // data.json 中保存 IOC 国家代码，输出时转换为约定国家名
    private static final Map<String, String> COUNTRY_NAMES = Map.ofEntries(
        Map.entry("AUS", "Australia"),
        Map.entry("CAN", "Canada"),
        Map.entry("CHN", "China"),
        Map.entry("FRA", "France"),
        Map.entry("GBR", "Great Britain"),
        Map.entry("GER", "Germany"),
        Map.entry("ITA", "Italy"),
        Map.entry("JPN", "Japan"),
        Map.entry("MEX", "Mexico"),
        Map.entry("PRK", "North Korea"),
        Map.entry("RUS", "Russia"),
        Map.entry("UKR", "Ukraine"),
        Map.entry("USA", "United States")
    );

    public static void printPlayers(List<Player> players, PrintWriter writer) {
        if (players == null) {
            return;
        }

        // 同一选手可能同时出现在多个项目中；按姓名+国家+性别去重，保留首次出现的记录
        List<Player> uniquePlayers = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Player player : players) {
            if (player == null) {
                continue;
            }
            String key = player.fullName + "\u0000" + player.country + "\u0000" + player.gender;
            if (seen.add(key)) {
                uniquePlayers.add(player);
            }
        }

        // 按国籍英文名升序，国籍相同按姓氏升序
        uniquePlayers.sort(Comparator.comparing((Player p) -> displayCountry(p.country))
                                     .thenComparing(p -> p.lastName));

        for (Player player : uniquePlayers) {
            writer.print("Full Name:" + player.fullName + "\n");
            writer.print("Gender:" + player.gender + "\n");
            writer.print("Country:" + displayCountry(player.country) + "\n");
            writer.print("-----\n");
        }
    }

    private static String displayCountry(String country) {
        return country == null ? "" : COUNTRY_NAMES.getOrDefault(country, country);
    }
}