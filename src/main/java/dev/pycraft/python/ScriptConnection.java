package dev.pycraft.python;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * The private line between the mod and one script's Python process. The mod listens on a port of this computer
 * only, and the script must first send a one-time code, so no other program can pose as the script. After that,
 * each line from the script is a request ({"id", "op", "args"}) and each line back is its answer.
 */
final class ScriptConnection implements Closeable {
    private static final Gson GSON = new Gson();
    private static final int WAIT_STEP_MILLIS = 200;

    private final ServerSocket server;
    private final String token;

    ScriptConnection() throws IOException {
        server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        server.setSoTimeout(WAIT_STEP_MILLIS);
        byte[] code = new byte[16];
        new SecureRandom().nextBytes(code);
        token = HexFormat.of().formatHex(code);
    }

    int port() {
        return server.getLocalPort();
    }

    String token() {
        return token;
    }

    /**
     * Waits for the script to connect, sends it the script, then answers its requests until it ends. Gives up
     * waiting for the connection as soon as {@code stillRunning} turns false (the process ended or was stopped).
     */
    void serve(String script, MinecraftBridge bridge, BooleanSupplier stillRunning) throws IOException {
        Socket socket = acceptFromScript(stillRunning);
        if (socket == null) {
            return;
        }
        try (socket;
                BufferedReader requests = new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                OutputStream answers = socket.getOutputStream()) {
            JsonObject greeting = JsonParser.parseString(requests.readLine()).getAsJsonObject();
            if (!token.equals(greeting.get("token").getAsString())) {
                return;
            }
            send(answers, Map.of("script", script));
            String line;
            while ((line = requests.readLine()) != null) {
                send(answers, answer(JsonParser.parseString(line).getAsJsonObject(), bridge));
            }
        } catch (IOException | RuntimeException e) {
            if (stillRunning.getAsBoolean()) {
                throw e instanceof IOException io ? io : new IOException(e);
            }
        }
    }

    private Socket acceptFromScript(BooleanSupplier stillRunning) throws IOException {
        while (stillRunning.getAsBoolean()) {
            try {
                return server.accept();
            } catch (SocketTimeoutException e) {
                // not connected yet; check that the process is still there and wait again
            }
        }
        return null;
    }

    private static Map<String, Object> answer(JsonObject request, MinecraftBridge bridge) {
        Map<String, Object> answer = new HashMap<>();
        answer.put("id", request.get("id").getAsLong());
        try {
            answer.put("result", call(bridge, request.get("op").getAsString(), request.getAsJsonArray("args")));
        } catch (RuntimeException e) {
            answer.put("internal_error", String.valueOf(e));
        }
        return answer;
    }

    /** Only these operations exist; anything else is refused. */
    private static Object call(MinecraftBridge bridge, String operation, JsonArray args) {
        return switch (operation) {
            case "maxGiveCount" -> bridge.maxGiveCount();
            case "give" -> bridge.give(args.get(0).getAsString(), args.get(1).getAsInt());
            case "announce" -> bridge.announce(args.get(0).getAsString());
            case "chat" -> bridge.chat(strings(args.get(0).getAsJsonArray()), strings(args.get(1).getAsJsonArray()));
            case "plotMap" -> bridge.plotMap(integers(args.get(0).getAsJsonArray()),
                    args.size() > 1 && !args.get(1).isJsonNull() ? args.get(1).getAsString() : null);
            case "quizShape" -> bridge.quizShape();
            case "imageTransformed" -> bridge.imageTransformed(args.get(0).getAsInt());
            case "checkQuiz" -> bridge.checkQuiz(numberLists(args.get(0).getAsJsonArray()));
            case "playerPosition" -> bridge.playerPosition();
            case "isInAir" -> bridge.isInAir();
            case "facing" -> bridge.facing();
            case "blockPosition" -> bridge.blockPosition();
            case "setBlock" -> bridge.setBlock(flag(args, 0), number(args, 1), flag(args, 2), number(args, 3),
                    flag(args, 4), number(args, 5), args.get(6).getAsString());
            case "blockAt" -> bridge.blockAt(flag(args, 0), number(args, 1), flag(args, 2), number(args, 3),
                    flag(args, 4), number(args, 5));
            case "layer" -> bridge.layer(flag(args, 0), number(args, 1), flag(args, 2), number(args, 3),
                    flag(args, 4), number(args, 5), flag(args, 6), number(args, 7), flag(args, 8), number(args, 9),
                    flag(args, 10), number(args, 11));
            case "fillLayer" -> bridge.fillLayer(flag(args, 0), number(args, 1), flag(args, 2), number(args, 3),
                    flag(args, 4), number(args, 5), args.get(6).getAsInt(), args.get(7).getAsInt(),
                    integers(args.get(8).getAsJsonArray()));
            default -> throw new IllegalArgumentException("unknown request " + operation);
        };
    }

    private static int[] integers(JsonArray values) {
        int[] result = new int[values.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = values.get(i).getAsInt();
        }
        return result;
    }

    /** Each element of a JSON list as an array of numbers, or null where the element is null. */
    private static List<double[]> numberLists(JsonArray lists) {
        List<double[]> result = new ArrayList<>();
        lists.forEach(list -> {
            if (list.isJsonNull()) {
                result.add(null);
                return;
            }
            JsonArray values = list.getAsJsonArray();
            double[] numbers = new double[values.size()];
            for (int i = 0; i < numbers.length; i++) {
                numbers[i] = values.get(i).getAsDouble();
            }
            result.add(numbers);
        });
        return result;
    }

    /** The texts in a JSON list, with null where the list has null. */
    private static List<String> strings(JsonArray values) {
        List<String> result = new ArrayList<>();
        values.forEach(value -> result.add(value.isJsonNull() ? null : value.getAsString()));
        return result;
    }

    private static boolean flag(JsonArray args, int index) {
        return args.get(index).getAsBoolean();
    }

    private static double number(JsonArray args, int index) {
        return args.get(index).getAsDouble();
    }

    private static void send(OutputStream output, Map<String, Object> message) throws IOException {
        output.write((GSON.toJson(message) + "\n").getBytes(StandardCharsets.UTF_8));
        output.flush();
    }

    @Override
    public void close() throws IOException {
        server.close();
    }
}
