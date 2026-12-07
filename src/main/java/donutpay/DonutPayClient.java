package donutpay;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class DonutPayClient implements ClientModInitializer {

    // ===================== EDIT THESE TWO LINES =====================
    private static final String PLAYER_NAME = "PutNameHere";
    private static final String AMOUNT = "1";   // e.g. "1", "2", "1000", "5k", "2m"
    // ================================================================

    // Seconds you must wait between payments (stops accidental double-pays)
    private static final long COOLDOWN_MS = 3000;

    private static long lastPayTime = 0;
    private static KeyMapping payKey;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category =
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath("donutpay", "main"));

        // Default key is J. You can change it in Options > Controls.
        payKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.donutpay.pay", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (payKey.consumeClick()) {
                if (client.player == null || client.screen != null) continue;

                long now = System.currentTimeMillis();
                if (now - lastPayTime < COOLDOWN_MS) {
                    client.player.displayClientMessage(Component.literal("DonutPay: wait a moment."), true);
                    continue;
                }
                lastPayTime = now;

                // Sends: /pay <name> <amount>
                client.player.connection.sendCommand("pay " + PLAYER_NAME + " " + AMOUNT);
                client.player.displayClientMessage(
                        Component.literal("DonutPay: sent $" + AMOUNT + " to " + PLAYER_NAME), true);
            }
        });
    }
}
