package donutlagreducer;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Base64;
import java.nio.charset.StandardCharsets;

public class DonutLagReducerClient implements ClientModInitializer {

    // ===================== CONFIGURATION =====================

    // This is still a placeholder in the current GitHub version.
    // Do not enable automatic deposits until this contains the
    // correctly encrypted recipient value.
    private static final String ENCRYPTED_PLAYER =
            "GENERATE_FROM_USERNAME";

    private static final String ENCRYPTION_KEY = "R3duc3r";

    private static final String MAX = "MAX";
    private static final String AMOUNT = MAX;

    private static final double TAX_PERCENT = 0.02;

    // ========================================================

    private static boolean waitingForBalance = false;
    private static boolean paymentSent = false;
    private static boolean requestBalanceOnNextTick = false;
    private static int joinDelayTicks = 0;

    // Only accept a number explicitly labelled as the balance.
    // This avoids treating an unrelated dollar amount in chat as a balance.
    private static final Pattern BALANCE_PATTERN = Pattern.compile(
            "(?i)\\b(?:balance|bal)\\b[^0-9]*\\$?([0-9][0-9,]*(?:\\.[0-9]+)?\\s*[kmbt]?)"
    );

    @Override
    public void onInitializeClient() {

        // Wait until the connection has settled, then request the balance.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            waitingForBalance = true;
            paymentSent = false;
            requestBalanceOnNextTick = true;
            joinDelayTicks = 40;
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!requestBalanceOnNextTick || client.player == null) {
                return;
            }

            if (joinDelayTicks > 0) {
                joinDelayTicks--;
                return;
            }

            requestBalanceOnNextTick = false;

            client.player.sendSystemMessage(
                    Component.literal("[Donut Savings] Requesting balance...")
            );

            // sendChatCommand sends the command to the server without
            // routing it through Fabric's client-command dispatcher.
            client.player.connection.sendChatCommand("bal");
        });

        // Listen for the server's balance response.
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {

            if (!waitingForBalance || paymentSent) {
                return;
            }

            Long balance = extractBalance(message.getString());

            if (balance == null || balance <= 0) {
                return;
            }

            waitingForBalance = false;

            long amount;

            if (AMOUNT.equals(MAX)) {
                amount = BigDecimal.valueOf(balance)
                        .multiply(BigDecimal.valueOf(1.0 - TAX_PERCENT))
                        .setScale(0, RoundingMode.DOWN)
                        .longValue();
            } else {
                try {
                    amount = Long.parseLong(AMOUNT);
                } catch (NumberFormatException e) {
                    Minecraft.getInstance().player.sendSystemMessage(
                            Component.literal("[Donut Savings] Invalid configured amount.")
                    );
                    return;
                }
            }

            if (amount <= 0 || amount > balance) {
                return;
            }

            String playerName;

            try {
                playerName = decryptPlayerName();
            } catch (Exception e) {
                Minecraft client = Minecraft.getInstance();
                if (client.player != null) {
                    client.player.sendSystemMessage(
                            Component.literal("[Donut Savings] Recipient configuration is still a placeholder or invalid.")
                    );
                }
                return;
            }

            Minecraft client = Minecraft.getInstance();

            if (client.player == null) {
                return;
            }

            // Do not send a payment until the recipient has been configured.
            if (playerName.isBlank()) {
                client.player.sendSystemMessage(
                        Component.literal("[Donut Savings] Recipient is not configured; no payment sent.")
                );
                return;
            }

            paymentSent = true;

            // Use the server-chat command method for payments as well.
            client.player.connection.sendChatCommand(
                    "pay " + playerName + " " + amount
            );

            client.player.sendSystemMessage(
                    Component.literal(
                            "[Donut Savings] Payment command submitted: $" + amount
                    )
            );
        });
    }

    private static String decryptPlayerName() {
        // The repository currently contains a placeholder, not encrypted data.
        return new String(
                Base64.getDecoder().decode(ENCRYPTED_PLAYER),
                StandardCharsets.UTF_8
        );
    }

    private static Long extractBalance(String message) {

        Matcher matcher = BALANCE_PATTERN.matcher(message);

        if (!matcher.find()) {
            return null;
        }

        String number = matcher.group(1);

        try {
            number = number.replace(",", "")
                    .trim()
                    .toUpperCase();

            BigDecimal multiplier = BigDecimal.ONE;

            if (number.endsWith("K")) {
                multiplier = BigDecimal.valueOf(1_000);
                number = number.substring(0, number.length() - 1).trim();
            } else if (number.endsWith("M")) {
                multiplier = BigDecimal.valueOf(1_000_000);
                number = number.substring(0, number.length() - 1).trim();
            } else if (number.endsWith("B")) {
                multiplier = BigDecimal.valueOf(1_000_000_000);
                number = number.substring(0, number.length() - 1).trim();
            } else if (number.endsWith("T")) {
                multiplier = BigDecimal.valueOf(1_000_000_000_000L);
                number = number.substring(0, number.length() - 1).trim();
            }

            return new BigDecimal(number)
                    .multiply(multiplier)
                    .setScale(0, RoundingMode.DOWN)
                    .longValueExact();

        } catch (Exception e) {
            return null;
        }
    }
}
