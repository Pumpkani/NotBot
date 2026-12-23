package dev.bytelabs.notbot.join;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.lookup.NetworkInfo;
import dev.bytelabs.notbot.text.Text;
import dev.bytelabs.notbot.ui.Ui;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

final class JoinAlert {

    private final NotBot plugin;

    JoinAlert(NotBot plugin) {
        this.plugin = plugin;
    }

    void send(Player player, Session session) {
        Risk risk = session.risk();
        if (!plugin.settings().alerts() || risk.score() < plugin.settings().alertMinimumRisk()) {
            return;
        }
        Component message = message(player, session, risk);
        for (Player admin : plugin.staff()) {
            if (plugin.alertsMuted(admin)) {
                continue;
            }
            admin.sendMessage(message);
            if (plugin.settings().alertSound()) {
                if (risk.score() >= 50) {
                    Ui.sound(admin, "block.note_block.bell", 0.7f, 0.7f);
                } else {
                    Ui.sound(admin, "block.note_block.hat", 0.4f, 1.4f);
                }
            }
        }
    }

    private Component message(Player player, Session session, Risk risk) {
        String colour = risk.level().colour();
        Component headline = plugin.messages().prefixed(Text.of("{face}<accent>{name}<gray> joined · <" + colour + ">{score}% risk",
            "face", Text.face(session.name()), "name", session.name(), "score", risk.score()));
        Component button = Text.of("  <icon:view><main>[View join overview]")
            .clickEvent(ClickEvent.runCommand("/notbot check " + session.id()))
            .hoverEvent(HoverEvent.showText(hover(session, risk)));
        return Component.textOfChildren(headline, Component.newline(), details(player, session), Component.newline(), button);
    }

    private Component details(Player player, Session session) {
        List<Component> parts = new ArrayList<>();
        parts.add(session.firstJoin() ? Text.of("<icon:star><accent>First join")
            : Text.of("<icon:star>Join <accent>#{count}", "count", session.record().joins()));
        parts.add(Text.of("<icon:ping>{ping}ms", "ping", player.getPing()));
        NetworkInfo network = session.network();
        if (network != null) {
            parts.add(Text.of("<icon:location>{place}", "place", network.country()));
            if (network.proxy()) {
                parts.add(Text.of("<icon:network><main>{kind}", "kind", network.kind()));
            }
        }
        if (session.related() > 0) {
            parts.add(Text.of("<icon:accounts><warn>{count} alts", "count", session.related()));
        }
        Component line = Component.text("  ");
        for (int i = 0; i < parts.size(); i++) {
            line = line.append(parts.get(i)).append(i == parts.size() - 1 ? Component.empty() : Text.of(" <dim>· "));
        }
        return line;
    }

    private Component hover(Session session, Risk risk) {
        List<Component> lines = new ArrayList<>();
        lines.add(Text.of("<icon:address><accent>{address}", "address", plugin.shownAddress(session.address())));
        risk.signals().forEach(signal -> lines.add(Text.of("<dim>• <gray>{text}", "text", signal.text())));
        lines.add(Text.of("<accent>Click to open the overview"));
        return Text.lines(lines);
    }
}
