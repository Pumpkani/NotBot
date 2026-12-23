package dev.bytelabs.notbot.ui;

import dev.bytelabs.notbot.NotBot;
import dev.bytelabs.notbot.text.Text;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class DialogRenderer implements Renderer {

    private static final int BODY_WIDTH = 310;
    private static final int PORTRAIT_WIDTH = 220;
    private static final int INPUT_WIDTH = 250;
    private static final ClickCallback.Options CLICK = ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build();

    private final NotBot plugin;

    public DialogRenderer(NotBot plugin) {
        this.plugin = plugin;
    }

    @Override
    public void show(Player player, Screen screen) {
        Dialog dialog = Dialog.create(factory -> factory.empty()
            .base(DialogBase.builder(screen.title())
                .canCloseWithEscape(!screen.isLocked())
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .body(body(screen))
                .inputs(screen.fields().stream().map(DialogRenderer::input).toList())
                .build())
            .type(type(screen)));
        player.showDialog(dialog);
    }

    private DialogType type(Screen screen) {
        ActionButton exit = screen.exit() == null ? null : button(screen, screen.exit());
        if (screen.buttons().isEmpty()) {
            return exit == null ? DialogType.notice() : DialogType.notice(exit);
        }
        List<ActionButton> buttons = screen.buttons().stream().map(button -> button(screen, button)).toList();
        return DialogType.multiAction(buttons, exit, screen.columns());
    }

    private static List<DialogBody> body(Screen screen) {
        List<DialogBody> body = new ArrayList<>();
        if (screen.portrait() != null) {
            body.add(DialogBody.item(screen.portrait())
                .description(DialogBody.plainMessage(Text.lines(screen.caption()), PORTRAIT_WIDTH))
                .showDecorations(false)
                .showTooltip(false)
                .build());
        }
        List<Component> lines = new ArrayList<>();
        for (Screen.Section section : screen.sections()) {
            if (!lines.isEmpty()) {
                lines.add(Component.empty());
            }
            lines.add(section.heading());
            lines.addAll(section.lines());
        }
        if (!lines.isEmpty()) {
            body.add(DialogBody.plainMessage(Text.lines(lines), BODY_WIDTH));
        }
        return body;
    }

    private static DialogInput input(Field field) {
        return switch (field) {
            case Field.Input input -> DialogInput.text(input.key(), input.label())
                .initial(input.initial()).maxLength(input.maxLength()).width(INPUT_WIDTH).build();
            case Field.Toggle toggle -> DialogInput.bool(toggle.key(), toggle.label(), toggle.on(), "true", "false");
            case Field.Choice choice -> DialogInput.singleOption(choice.key(), choice.label(), choice.options().entrySet().stream()
                .map(option -> SingleOptionDialogInput.OptionEntry.create(option.getKey(), Component.text(option.getValue()),
                    option.getKey().equals(choice.initial())))
                .toList()).width(INPUT_WIDTH).build();
        };
    }

    private ActionButton button(Screen screen, Button button) {
        DialogAction action = switch (button.kind()) {
            case LINK -> DialogAction.staticAction(ClickEvent.openUrl(button.target()));
            case COPY -> DialogAction.staticAction(ClickEvent.copyToClipboard(button.target()));
            case RUN -> DialogAction.customClick((response, audience) -> {
                if (audience instanceof Player player) {
                    Answers answers = answers(screen, response);
                    Bukkit.getScheduler().runTask(plugin, () -> plugin.ui().click(player, screen, button, answers));
                }
            }, CLICK);
        };
        return ActionButton.builder(button.label()).tooltip(button.tooltip()).width(button.width()).action(action).build();
    }

    private static Answers answers(Screen screen, DialogResponseView response) {
        Map<String, String> values = new HashMap<>();
        for (Field field : screen.fields()) {
            Object value = field instanceof Field.Toggle ? response.getBoolean(field.key()) : response.getText(field.key());
            values.put(field.key(), value == null ? field.initial() : value.toString());
        }
        return new Answers(values);
    }
}
