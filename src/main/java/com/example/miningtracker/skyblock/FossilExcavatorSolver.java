package com.example.miningtracker.skyblock;

import com.example.miningtracker.config.MiningTrackerConfig;
import com.example.miningtracker.mixin.AbstractContainerScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hypixel SkyBlock Fossil Excavator solver (9x6 chisel grid).
 * Highlights highest-probability unexplored dirt tiles in green and alternative valid tiles in blue.
 */
public final class FossilExcavatorSolver {
    private static final int WIDTH = 9;
    private static final int HEIGHT = 6;
    private static final Pattern PERCENTAGE_PATTERN = Pattern.compile("Fossil Excavation Progress:\\s*(\\d{1,2}(?:\\.\\d)?)%");
    private static final Pattern CHARGES_PATTERN = Pattern.compile("Chisel Charges Remaining:\\s*(\\d{1,2})");

    private static final List<Permutation> ALL_PERMUTATIONS = buildAllPermutations();

    private enum TileState {
        UNKNOWN,
        EMPTY,
        FOSSIL
    }

    private enum Transform {
        R0, R90, R180, R270,
        FLIP_R0, FLIP_R90, FLIP_R180, FLIP_R270
    }

    private record FossilDef(String name, String percentage, int tileCount, int[][] grid, List<Transform> transforms) {
    }

    private record Permutation(FossilDef fossil, TileState[][] grid, int xOffset, int yOffset) {
        boolean isValid(TileState[][] board, String detectedPct) {
            if (detectedPct != null && !detectedPct.equals(fossil.percentage)) {
                return false;
            }
            for (int y = 0; y < HEIGHT; y++) {
                for (int x = 0; x < WIDTH; x++) {
                    TileState s = board[y][x];
                    if (s == TileState.UNKNOWN) {
                        continue;
                    }
                    TileState expected = stateAt(x, y);
                    if (s == TileState.FOSSIL && expected != TileState.FOSSIL) {
                        return false;
                    }
                    if (s == TileState.EMPTY && expected == TileState.FOSSIL) {
                        return false;
                    }
                }
            }
            return true;
        }

        boolean isFossilAt(int boardX, int boardY) {
            return stateAt(boardX, boardY) == TileState.FOSSIL;
        }

        private TileState stateAt(int boardX, int boardY) {
            int gx = boardX - xOffset;
            int gy = boardY - yOffset;
            int gh = grid.length;
            int gw = grid[0].length;
            if (gx < 0 || gx >= gw || gy < 0 || gy >= gh) {
                return TileState.EMPTY;
            }
            return grid[gy][gx];
        }
    }

    private static final List<FossilDef> FOSSILS = List.of(
            new FossilDef("Tusk", "12.5", 8, new int[][]{
                    {0, 0, 0, 0, 1},
                    {0, 1, 0, 0, 1},
                    {1, 0, 0, 0, 1},
                    {0, 1, 0, 1, 0},
                    {0, 0, 1, 0, 0}
            }, List.of(Transform.R0, Transform.R90, Transform.R180, Transform.FLIP_R270)),
            new FossilDef("Ugly", "6.2", 16, new int[][]{
                    {0, 0, 1, 1, 0, 0},
                    {0, 1, 1, 1, 1, 0},
                    {1, 1, 1, 1, 1, 1},
                    {0, 1, 1, 1, 1, 0}
            }, List.of(Transform.R0, Transform.R90, Transform.R180, Transform.R270)),
            new FossilDef("Webbed", "10", 10, new int[][]{
                    {0, 0, 0, 1, 0, 0, 0},
                    {1, 0, 0, 1, 0, 0, 1},
                    {0, 1, 0, 1, 0, 1, 0},
                    {0, 0, 1, 1, 1, 0, 0}
            }, List.of(Transform.R0, Transform.FLIP_R0)),
            new FossilDef("Footprint", "7.7", 13, new int[][]{
                    {1, 0, 1, 0, 1},
                    {1, 0, 1, 0, 1},
                    {0, 1, 1, 1, 0},
                    {0, 1, 1, 1, 0},
                    {0, 0, 1, 0, 0}
            }, List.of(Transform.R0, Transform.R90, Transform.R180, Transform.R270)),
            new FossilDef("Clubbed", "9.1", 11, new int[][]{
                    {0, 0, 0, 0, 0, 0, 1, 1},
                    {0, 1, 0, 0, 0, 0, 1, 1},
                    {1, 0, 0, 0, 0, 1, 0, 0},
                    {0, 1, 1, 1, 1, 0, 0, 0}
            }, List.of(Transform.R0, Transform.R180, Transform.FLIP_R0, Transform.FLIP_R180)),
            new FossilDef("Spine", "8.3", 12, new int[][]{
                    {0, 0, 1, 1, 0, 0},
                    {0, 1, 1, 1, 1, 0},
                    {1, 1, 1, 1, 1, 1}
            }, List.of(Transform.R0, Transform.R90, Transform.R180, Transform.R270)),
            new FossilDef("Helix", "7.1", 14, new int[][]{
                    {1, 1, 1, 1, 1},
                    {1, 0, 0, 0, 1},
                    {1, 0, 1, 0, 1},
                    {1, 0, 1, 1, 1}
            }, List.of(Transform.R0, Transform.R90, Transform.R180, Transform.R270,
                    Transform.FLIP_R0, Transform.FLIP_R90, Transform.FLIP_R180, Transform.FLIP_R270)),
            new FossilDef("Claw", "7.7", 13, new int[][]{
                    {0, 1, 0, 0, 0, 0},
                    {1, 1, 1, 1, 0, 0},
                    {0, 1, 1, 0, 1, 0},
                    {0, 1, 0, 1, 0, 1},
                    {0, 0, 1, 0, 1, 0}
            }, List.of(Transform.R0, Transform.R90, Transform.R180, Transform.R270,
                    Transform.FLIP_R0, Transform.FLIP_R90, Transform.FLIP_R180, Transform.FLIP_R270))
    );

    private FossilExcavatorSolver() {
    }

    public static boolean isFossilExcavatorScreen(AbstractContainerScreen<?> screen) {
        if (screen == null || !MiningTrackerConfig.getInstance().isFossilExcavatorSolver()) {
            return false;
        }
        String title = screen.getTitle().getString();
        return title != null && title.contains("Fossil Excavator") && screen.getMenu() instanceof ChestMenu menu && menu.getRowCount() == 6;
    }

    public static void renderOverlay(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics) {
        if (!isFossilExcavatorScreen(screen) || !(screen.getMenu() instanceof ChestMenu menu)) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        List<Slot> slots = menu.slots;
        if (slots.size() < WIDTH * HEIGHT) {
            return;
        }

        TileState[][] board = new TileState[HEIGHT][WIDTH];
        String detectedPct = null;
        int chiselLeft = -1;
        int fossilTilesFound = 0;

        for (int i = 0; i < WIDTH * HEIGHT; i++) {
            int x = i % WIDTH;
            int y = i / WIDTH;
            ItemStack stack = slots.get(i).getItem();
            String itemPath = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            if ("white_stained_glass_pane".equals(itemPath)) {
                board[y][x] = TileState.FOSSIL;
                fossilTilesFound++;
            } else if ("brown_stained_glass_pane".equals(itemPath)) {
                board[y][x] = TileState.UNKNOWN;
            } else {
                board[y][x] = TileState.EMPTY;
            }

            if ((chiselLeft < 0 || detectedPct == null) && !stack.isEmpty()) {
                for (Component line : stack.getTooltipLines(Item.TooltipContext.EMPTY, client.player, TooltipFlag.NORMAL)) {
                    String s = line.getString();
                    if (chiselLeft < 0) {
                        Matcher cm = CHARGES_PATTERN.matcher(s);
                        if (cm.find()) {
                            chiselLeft = Integer.parseInt(cm.group(1));
                        }
                    }
                    if (detectedPct == null && "white_stained_glass_pane".equals(itemPath)) {
                        Matcher pm = PERCENTAGE_PATTERN.matcher(s);
                        if (pm.find()) {
                            detectedPct = pm.group(1);
                        }
                    }
                }
            }
        }

        List<Permutation> valid = new ArrayList<>();
        int minLeft = 99;
        for (Permutation perm : ALL_PERMUTATIONS) {
            if (perm.isValid(board, detectedPct)) {
                valid.add(perm);
                minLeft = Math.min(minLeft, Math.max(0, perm.fossil.tileCount - fossilTilesFound));
            }
        }
        if (valid.isEmpty() && detectedPct != null) {
            for (Permutation perm : ALL_PERMUTATIONS) {
                if (perm.isValid(board, null)) {
                    valid.add(perm);
                    minLeft = Math.min(minLeft, Math.max(0, perm.fossil.tileCount - fossilTilesFound));
                }
            }
        }

        int leftPos = ((AbstractContainerScreenAccessor) screen).miningtracker$getLeftPos();
        int topPos = ((AbstractContainerScreenAccessor) screen).miningtracker$getTopPos();

        if (!valid.isEmpty()) {
            double[] probs = new double[WIDTH * HEIGHT];
            double maxProb = 0.0;
            for (int y = 0; y < HEIGHT; y++) {
                for (int x = 0; x < WIDTH; x++) {
                    if (board[y][x] == TileState.UNKNOWN) {
                        int hits = 0;
                        for (Permutation perm : valid) {
                            if (perm.isFossilAt(x, y)) {
                                hits++;
                            }
                        }
                        double p = hits / (double) valid.size();
                        probs[y * WIDTH + x] = p;
                        if (p > maxProb) {
                            maxProb = p;
                        }
                    }
                }
            }

            for (int i = 0; i < WIDTH * HEIGHT; i++) {
                double p = probs[i];
                if (p <= 0.0) {
                    continue;
                }
                Slot slot = slots.get(i);
                int sx = leftPos + slot.x;
                int sy = topPos + slot.y;
                if (Math.abs(p - maxProb) < 1e-6) {
                    graphics.fill(sx, sy, sx + 16, sy + 16, 0x8833DD55);
                } else {
                    int alpha = Math.max(40, Math.min(180, (int) (p * 200)));
                    graphics.fill(sx, sy, sx + 16, sy + 16, (alpha << 24) | 0x3B82F6);
                }
            }
        }

        // Info panel above/left of chest
        String uniqueFossil = null;
        if (!valid.isEmpty()) {
            uniqueFossil = valid.getFirst().fossil.name;
            for (Permutation p : valid) {
                if (!p.fossil.name.equals(uniqueFossil)) {
                    uniqueFossil = null;
                    break;
                }
            }
        }

        int panelW = 148;
        int panelX = Math.max(6, leftPos - panelW - 8);
        int panelY = topPos + 6;
        int panelH = 62;
        graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xCC11141B);
        graphics.fill(panelX, panelY, panelX + panelW, panelY + 1, 0xFF38BDF8);
        graphics.text(client.font, "Fossil Excavator Solver", panelX + 7, panelY + 6, 0xFF38BDF8, true);
        graphics.text(client.font, "Wzory: " + valid.size(), panelX + 7, panelY + 19, 0xFFE5E7EB, true);
        String minTxt = valid.isEmpty() ? "-" : String.valueOf(minLeft);
        int minColor = (chiselLeft >= 0 && !valid.isEmpty() && chiselLeft < minLeft) ? 0xFFFF5555 : 0xFF55FF55;
        graphics.text(client.font, "Min. klików: " + minTxt + (chiselLeft >= 0 ? " (dłuto: " + chiselLeft + ")" : ""),
                panelX + 7, panelY + 31, minColor, true);
        String nameTxt = uniqueFossil != null ? "Skamielina: " + uniqueFossil : (detectedPct != null ? "Postęp: " + detectedPct + "%" : "Kliknij zielone pola");
        graphics.text(client.font, nameTxt, panelX + 7, panelY + 44, 0xFFFACC15, true);
    }

    private static List<Permutation> buildAllPermutations() {
        List<Permutation> list = new ArrayList<>();
        for (FossilDef f : FOSSILS) {
            TileState[][] base = toStateGrid(f.grid);
            for (Transform t : f.transforms) {
                TileState[][] g = applyTransform(base, t);
                int gh = g.length;
                int gw = g[0].length;
                for (int ox = 0; ox <= WIDTH - gw; ox++) {
                    for (int oy = 0; oy <= HEIGHT - gh; oy++) {
                        list.add(new Permutation(f, g, ox, oy));
                    }
                }
            }
        }
        return list;
    }

    private static TileState[][] toStateGrid(int[][] raw) {
        TileState[][] res = new TileState[raw.length][raw[0].length];
        for (int y = 0; y < raw.length; y++) {
            for (int x = 0; x < raw[0].length; x++) {
                res[y][x] = raw[y][x] == 1 ? TileState.FOSSIL : TileState.EMPTY;
            }
        }
        return res;
    }

    private static TileState[][] applyTransform(TileState[][] g, Transform t) {
        return switch (t) {
            case R0 -> g;
            case R90 -> rotate90(g);
            case R180 -> rotate90(rotate90(g));
            case R270 -> rotate90(rotate90(rotate90(g)));
            case FLIP_R0 -> flipV(g);
            case FLIP_R90 -> rotate90(flipV(g));
            case FLIP_R180 -> rotate90(rotate90(flipV(g)));
            case FLIP_R270 -> rotate90(rotate90(rotate90(flipV(g))));
        };
    }

    private static TileState[][] flipV(TileState[][] g) {
        int h = g.length;
        int w = g[0].length;
        TileState[][] out = new TileState[h][w];
        for (int y = 0; y < h; y++) {
            System.arraycopy(g[h - 1 - y], 0, out[y], 0, w);
        }
        return out;
    }

    private static TileState[][] rotate90(TileState[][] g) {
        int h = g.length;
        int w = g[0].length;
        TileState[][] out = new TileState[w][h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out[x][h - 1 - y] = g[y][x];
            }
        }
        return out;
    }
}
