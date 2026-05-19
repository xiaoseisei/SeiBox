package com.seibox.minibox.game;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class GameService {

    public HomeResponse loadHome() {
        return new HomeResponse(List.of(
            new HomeSection("自制小游戏", List.of(
                clickerSummary(),
                shopSummary()
            ))
        ));
    }

    public GameDetail getDetail(Long gameId, String baseUrl) {
        GameDefinition game = resolveGame(gameId);
        return new GameDetail(
            game.id(),
            game.name(),
            game.description(),
            game.screenshots(),
            game.tags(),
            buildLaunchUrl(baseUrl, game.launchPath())
        );
    }

    private GameDefinition resolveGame(Long gameId) {
        if (gameId != null && gameId == 2L) {
            return shopDefinition();
        }
        return clickerDefinition();
    }

    private GameSummary clickerSummary() {
        GameDefinition game = clickerDefinition();
        return new GameSummary(
            game.id(),
            game.name(),
            game.description(),
            "",
            game.tags(),
            game.score()
        );
    }

    private GameSummary shopSummary() {
        GameDefinition game = shopDefinition();
        return new GameSummary(
            game.id(),
            game.name(),
            game.description(),
            "",
            game.tags(),
            game.score()
        );
    }

    private GameDefinition clickerDefinition() {
        return new GameDefinition(
            1L,
            "像素冒险",
            "点击收集金币、升级关卡并测试存档与分享闭环的像素风 H5 游戏。",
            List.of("像素", "点击", "存档", "分享"),
            List.of("开局准备", "像素收集", "升级提示"),
            9.4,
            "/h5/clicker-game/index.html"
        );
    }

    private GameDefinition shopDefinition() {
        return new GameDefinition(
            2L,
            "星际守望",
            "验证支付、发货、背包与存档恢复的星际题材 H5 游戏。",
            List.of("内购", "背包", "支付", "发货"),
            List.of("星际商店", "支付确认", "库存回看"),
            9.1,
            "/h5/shop-game/index.html"
        );
    }

    private String buildLaunchUrl(String baseUrl, String launchPath) {
        return UriComponentsBuilder.fromUriString(baseUrl)
            .path(launchPath)
            .build()
            .toUriString();
    }

    private record GameDefinition(
        Long id,
        String name,
        String description,
        List<String> tags,
        List<String> screenshots,
        double score,
        String launchPath
    ) {
    }
}
