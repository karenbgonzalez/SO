import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Random;
import javax.swing.*;
import javax.swing.Timer;

/**
 * Space Invaders Cooperativo - VERSÃO SEQUENCIAL 
 *
 * O programa NÃO cria nenhuma thread. Um javax.swing.Timer chama GameLoop.tick() a cada
 * ~16 ms. Cada tick executa as etapas uma depois da outra:
 *
 *   Jogadores -> Inimigos -> Chefão -> Tiros -> Colisões -> PowerUps -> Ondas -> desenho
 *
 * Como há um único fluxo, não é preciso nenhum mecanismo de sincronização.
 *
 * Compilar:  javac -encoding UTF-8 SpaceInvaders.java
 * Executar:  java SpaceInvaders
 *
 * Controles:
 *   Jogador 1: A / D (mover) e ESPAÇO (atirar)
 *   Jogador 2: SETAS ESQ/DIR (mover) e ENTER (atirar)
 *   L = liga/desliga "IA lenta" (mostra que uma etapa lenta trava o jogo inteiro)
 *   H = mostra/esconde o log
 *   R = reinicia / M = volta ao menu (na tela de game over)
 */
public class SpaceInvaders {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(Menu::show);
    }

    /** Monta estado + tela + loop e abre a janela do jogo. */
    static void startGame(Difficulty difficulty) {
        GameLog.clear();
        GameState state = new GameState(difficulty, Skins.colorOf(1), Skins.colorOf(2));
        GamePanel panel = new GamePanel(state);
        GameLoop loop = new GameLoop(state, panel);
        panel.loop = loop;

        JFrame frame = new JFrame("Space Invaders Cooperativo - Sequencial");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setResizable(false);
        frame.add(panel);
        frame.pack();
        frame.setLocationRelativeTo(null);

        panel.onMenu = () -> {
            loop.stop();
            frame.dispose();
            Menu.show();
        };

        frame.setVisible(true);
        panel.requestFocusInWindow();
        loop.start();
    }

    // ======================================================================== configuração

    static final class Config {
        static final int GAME_W = 600, GAME_H = 640, LOG_W = 400;
        static final int FRAME_MS = 16;                 // ~60 quadros por segundo

        static final int PLAYER_W = 40, PLAYER_H = 20;
        static final double PLAYER_SPEED = 300;         // px/s
        static final long SHOT_COOLDOWN_MS = 300;
        static final int START_LIVES = 3, MAX_LIVES = 6;
        static final long INVULN_MS = 1500;

        static final int BULLET_W = 4, BULLET_H = 12;
        static final double BULLET_SPEED = 500, ENEMY_BULLET_SPEED = 260;

        static final int MAX_GROUPS = 5;
        static final int ENEMY_W = 32, ENEMY_H = 20, ENEMY_GAP = 14;
        static final int ENEMY_STEP = 10, ENEMY_DROP = 18;
        static final int ENEMY_BEAK_W = 6, ENEMY_BEAK_H = 6;
        static final int[] GROUP_DELAY_MS = { 500, 420, 350, 280, 240 };
        static final Color[] GROUP_COLORS = {
            new Color(255, 90, 90), new Color(255, 220, 80), new Color(120, 230, 120),
            new Color(190, 130, 255), new Color(255, 130, 170)
        };

        static final int BOSS_EVERY_WAVES = 10;
        static final int BOSS_BASE_HP = 100, BOSS_HP_PER_BOSS = 30;
        static final int BOSS_BEAKS = 5, BOSS_BEAK_W = 10, BOSS_BEAK_H = 8;
        static final double BOSS_TOP_Y = 40, BOSS_ENTER_SPEED = 60, BOSS_SPEED = 80;
        static final int BOSS_DROP = 14, BOSS_HIT_SCORE = 5, BOSS_KILL_SCORE = 200;

        static final int POWERUP_RAPID = 0, POWERUP_LIFE = 1, POWERUP_BOSS_HEAL = 2;
        static final int BOSS_HEAL_AMOUNT = 3;
        static final double POWERUP_DROP_CHANCE = 0.15, POWERUP_SPEED = 120;
        static final int POWERUP_SIZE = 18;
        static final long RAPID_DURATION_MS = 8000, RAPID_COOLDOWN_MS = 120;

        static final int SLOW_AI_MS = 150;              // custo da "IA lenta" (tecla L)
    }

    enum Difficulty {
        //      nome      grupos inim chance atraso velTiro vidaBoss msTiroBoss biquinhos
        NORMAL("Normal",  4,     8,   0.15,  1.00,  1.00,   1.0,     1000,      2),
        HARD  ("Difícil", 5,     11,  0.35,  0.75,  1.25,   1.5,     650,       3);

        final String label;
        final int groups, perGroup, bossShootMs, bossBeaksPerVolley;
        final double shootChance, delayFactor, bulletSpeedFactor, bossHpFactor;

        Difficulty(String label, int groups, int perGroup, double shootChance, double delayFactor,
                   double bulletSpeedFactor, double bossHpFactor, int bossShootMs, int bossBeaksPerVolley) {
            this.label = label; this.groups = groups; this.perGroup = perGroup;
            this.shootChance = shootChance; this.delayFactor = delayFactor;
            this.bulletSpeedFactor = bulletSpeedFactor; this.bossHpFactor = bossHpFactor;
            this.bossShootMs = bossShootMs; this.bossBeaksPerVolley = bossBeaksPerVolley;
        }
    }

    static final class Skins {
        static final Color[] PALETTE = {
            new Color(80, 220, 255), new Color(255, 170, 60), new Color(110, 230, 110),
            new Color(255, 90, 200), new Color(255, 230, 60), new Color(235, 235, 235),
            new Color(255, 100, 100), new Color(110, 130, 255)
        };
        static final String[] NAMES = { "Ciano", "Laranja", "Verde", "Rosa", "Amarelo", "Branco", "Vermelho", "Azul" };
        private static final int[] chosen = { 0, 1 };

        static Color colorOf(int player) { return PALETTE[chosen[player - 1]]; }
        static int indexOf(int player) { return chosen[player - 1]; }
        static boolean takenByOther(int player, int idx) { return chosen[2 - player] == idx; }

        static void select(int player, int idx) {
            if (!takenByOther(player, idx)) chosen[player - 1] = idx;
        }
    }

    // ======================================================================== entidades

    static class Player {
        final int id;
        final Color color;
        final double startX;
        double x, y;
        int score = 0, lives = Config.START_LIVES;
        long invulnerableUntil = 0, rapidUntil = 0, lastShot = 0;
        boolean left, right, shooting;

        Player(int id, double x, double y, Color color) {
            this.id = id; this.x = x; this.startX = x; this.y = y; this.color = color;
        }

        boolean isAlive() { return lives > 0; }

        void reset() {
            x = startX; score = 0; lives = Config.START_LIVES;
            invulnerableUntil = 0; rapidUntil = 0; lastShot = 0;
        }
    }

    static class Enemy {
        double x, y;
        final int group;
        boolean alive = true;

        Enemy(double x, double y, int group) { this.x = x; this.y = y; this.group = group; }
    }

    static class Bullet {
        final double x, vy;
        double y;
        final int owner;            // id do jogador, ou grupo inimigo (-1 = chefão)
        final boolean fromEnemy;
        boolean alive = true;

        Bullet(double x, double y, double vy, int owner, boolean fromEnemy) {
            this.x = x; this.y = y; this.vy = vy; this.owner = owner; this.fromEnemy = fromEnemy;
        }
    }

    static class PowerUp {
        final double x;
        double y;
        final int type, target;     // target 0 = qualquer jogador
        boolean alive = true;

        PowerUp(double x, double y, int type, int target) {
            this.x = x; this.y = y; this.type = type; this.target = target;
        }
    }

    static class Boss {
        double x, y;
        final int w, h, maxHp;
        int hp, dir = 1;
        boolean entering = true;
        long lastShot = 0;

        Boss(double x, double y, int w, int h, int hp) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.maxHp = hp; this.hp = hp;
        }
    }

    // ======================================================================== log

    static final class GameLog {
        private static final int MAX_LINES = 22;
        static final LinkedList<String> lines = new LinkedList<>();
        static boolean visible = true;

        static void add(String msg) {
            lines.addLast(msg);
            while (lines.size() > MAX_LINES) lines.removeFirst();
            System.out.println(msg);
        }

        static void clear() { lines.clear(); }
    }

    // ======================================================================== regras

    static class GameState {
        final Difficulty difficulty;
        final Player[] players;
        final List<Enemy> enemies = new ArrayList<>();
        final List<Bullet> bullets = new ArrayList<>();
        final List<PowerUp> powerUps = new ArrayList<>();
        Boss boss = null;
        private final int[] groupDir = new int[Config.MAX_GROUPS];
        private final Random rnd = new Random();
        int wave = 0;
        boolean gameOver = false;
        long startMs = System.currentTimeMillis(), endMs;

        GameState(Difficulty difficulty, Color c1, Color c2) {
            this.difficulty = difficulty;
            double y = Config.GAME_H - 50;
            players = new Player[] {
                new Player(1, Config.GAME_W / 3.0 - Config.PLAYER_W / 2.0, y, c1),
                new Player(2, 2 * Config.GAME_W / 3.0 - Config.PLAYER_W / 2.0, y, c2)
            };
        }

        void restartIfGameOver() {
            if (!gameOver) return;
            enemies.clear();
            bullets.clear();
            powerUps.clear();
            boss = null;
            wave = 0;
            gameOver = false;
            for (Player p : players) p.reset();
            startMs = System.currentTimeMillis();
            endMs = 0;
            GameLog.add("Jogo REINICIADO");
        }

        // ---- jogadores ----

        void updatePlayer(Player p, double dt) {
            if (gameOver || !p.isAlive()) return;
            double dir = (p.right ? 1 : 0) - (p.left ? 1 : 0);
            p.x += dir * Config.PLAYER_SPEED * dt;
            p.x = Math.max(0, Math.min(Config.GAME_W - Config.PLAYER_W, p.x));
        }

        void tryShoot(Player p) {
            if (gameOver || !p.isAlive() || !p.shooting) return;
            long now = System.currentTimeMillis();
            long cooldown = (now < p.rapidUntil) ? Config.RAPID_COOLDOWN_MS : Config.SHOT_COOLDOWN_MS;
            if (now - p.lastShot < cooldown) return;
            p.lastShot = now;
            bullets.add(new Bullet(p.x + Config.PLAYER_W / 2.0 - Config.BULLET_W / 2.0,
                                   p.y, -Config.BULLET_SPEED, p.id, false));
            GameLog.add("Jogador " + p.id + " atirou");
        }

        private void damage(Player p, String cause) {
            p.lives--;
            p.invulnerableUntil = System.currentTimeMillis() + Config.INVULN_MS;
            GameLog.add("Jogador " + p.id + " levou dano (" + cause + "), vidas: " + p.lives);
            if (p.lives <= 0) GameLog.add("Jogador " + p.id + " ELIMINADO");
            checkGameOver();
        }

        private void checkGameOver() {
            if (gameOver) return;
            for (Player p : players) if (p.isAlive()) return;
            gameOver = true;
            endMs = System.currentTimeMillis();
            GameLog.add("GAME OVER: os dois jogadores foram eliminados");
        }

        // ---- inimigos ----

        int groupDelay(int g) {
            double waveFactor = Math.max(0.35, 1.0 - 0.12 * (wave - 1));
            return (int) (Config.GROUP_DELAY_MS[g] * difficulty.delayFactor * waveFactor);
        }

        void moveGroup(int g) {
            if (gameOver) return;
            double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
            boolean any = false;
            for (Enemy e : enemies) {
                if (e.group != g) continue;
                any = true;
                minX = Math.min(minX, e.x);
                maxX = Math.max(maxX, e.x + Config.ENEMY_W);
            }
            if (!any) return;

            int dir = groupDir[g];
            boolean hitEdge = (dir > 0 && maxX + Config.ENEMY_STEP > Config.GAME_W)
                           || (dir < 0 && minX - Config.ENEMY_STEP < 0);
            if (!hitEdge) {
                for (Enemy e : enemies) if (e.group == g) e.x += dir * Config.ENEMY_STEP;
                return;
            }
            groupDir[g] = -dir;
            boolean invaded = false;
            for (Enemy e : enemies) {
                if (e.group != g) continue;
                e.y += Config.ENEMY_DROP;
                if (e.y + Config.ENEMY_H >= players[0].y) invaded = true;
            }
            GameLog.add("Grupo " + g + " desceu");
            if (invaded) {
                enemies.removeIf(e -> e.group == g);
                GameLog.add("Grupo " + g + " INVADIU a base!");
                for (Player p : players) if (p.isAlive()) damage(p, "invasão");
            }
        }

        void enemyShoot(int g) {
            if (gameOver || rnd.nextDouble() >= difficulty.shootChance) return;
            List<Enemy> group = new ArrayList<>();
            for (Enemy e : enemies) if (e.group == g) group.add(e);
            if (group.isEmpty()) return;
            Enemy shooter = group.get(rnd.nextInt(group.size()));
            bullets.add(new Bullet(shooter.x + Config.ENEMY_W / 2.0 - Config.BULLET_W / 2.0,
                                   shooter.y + Config.ENEMY_H + Config.ENEMY_BEAK_H,
                                   Config.ENEMY_BULLET_SPEED * difficulty.bulletSpeedFactor, g, true));
            GameLog.add("Grupo " + g + " atirou");
        }

        // ---- chefão ----

        private void spawnBoss() {
            int w = difficulty.perGroup * (Config.ENEMY_W + Config.ENEMY_GAP) - Config.ENEMY_GAP;
            int h = difficulty.groups * (Config.ENEMY_H + Config.ENEMY_GAP) - Config.ENEMY_GAP;
            int number = wave / Config.BOSS_EVERY_WAVES;
            int hp = (int) ((Config.BOSS_BASE_HP + Config.BOSS_HP_PER_BOSS * (number - 1)) * difficulty.bossHpFactor);
            boss = new Boss((Config.GAME_W - w) / 2.0, -h, w, h, hp);
            GameLog.add("ALERTA: CHEFÃO #" + number + " chegando (vida " + hp + ")");
        }

        void updateBoss(double dt) {
            if (boss == null || gameOver) return;
            long now = System.currentTimeMillis();
            if (boss.entering) {
                boss.y += Config.BOSS_ENTER_SPEED * dt;
                if (boss.y >= Config.BOSS_TOP_Y) {
                    boss.y = Config.BOSS_TOP_Y;
                    boss.entering = false;
                    boss.lastShot = now;
                    GameLog.add("Chefão em posição: LUTA!");
                }
                return;
            }
            boss.x += boss.dir * Config.BOSS_SPEED * dt;
            if (boss.x <= 0) {
                boss.x = 0; boss.dir = 1; bossDrop();
            } else if (boss.x + boss.w >= Config.GAME_W) {
                boss.x = Config.GAME_W - boss.w; boss.dir = -1; bossDrop();
            }
            if (now - boss.lastShot >= difficulty.bossShootMs) {
                boss.lastShot = now;
                bossVolley();
            }
        }

        private void bossDrop() {
            boss.y += Config.BOSS_DROP;
            GameLog.add("Chefão desceu");
            if (boss.y + boss.h >= players[0].y) {
                GameLog.add("O chefão ESMAGOU a base!");
                for (Player p : players) {
                    if (p.isAlive()) { p.lives = 1; damage(p, "chefão"); }
                }
            }
        }

        private void bossVolley() {
            List<Integer> beaks = new ArrayList<>();
            for (int i = 0; i < Config.BOSS_BEAKS; i++) beaks.add(i);
            Collections.shuffle(beaks, rnd);
            int shots = Math.min(difficulty.bossBeaksPerVolley, beaks.size());
            for (int k = 0; k < shots; k++) {
                double bx = boss.x + (beaks.get(k) + 0.5) * boss.w / Config.BOSS_BEAKS - Config.BULLET_W / 2.0;
                bullets.add(new Bullet(bx, boss.y + boss.h + Config.BOSS_BEAK_H,
                                       Config.ENEMY_BULLET_SPEED * difficulty.bulletSpeedFactor, -1, true));
            }
            GameLog.add("Chefão disparou " + shots + " tiros");
        }

        private void defeatBoss(int killerId) {
            players[killerId - 1].score += Config.BOSS_KILL_SCORE;
            GameLog.add("CHEFÃO DERROTADO por Jogador " + killerId + "!");
            for (Player p : players) {
                if (!p.isAlive()) continue;
                double px = boss.x + boss.w * (p.id == 1 ? 0.3 : 0.7) - Config.POWERUP_SIZE / 2.0;
                powerUps.add(new PowerUp(px, boss.y + boss.h / 2.0, Config.POWERUP_BOSS_HEAL, p.id));
            }
            boss = null;
        }

        // ---- tiros e colisões ----

        void moveBullets(double dt) {
            for (Bullet b : bullets) {
                b.y += b.vy * dt;
                if (b.y < -Config.BULLET_H || b.y > Config.GAME_H) b.alive = false;
            }
            bullets.removeIf(b -> !b.alive);
        }

        private static boolean overlaps(double ax, double ay, int aw, int ah,
                                        double bx, double by, int bw, int bh) {
            return ax < bx + bw && ax + aw > bx && ay < by + bh && ay + ah > by;
        }

        void checkCollisions() {
            long now = System.currentTimeMillis();
            for (Bullet b : bullets) {
                if (!b.alive) continue;
                if (!b.fromEnemy) {
                    for (Enemy e : enemies) {
                        if (!e.alive) continue;
                        if (overlaps(b.x, b.y, Config.BULLET_W, Config.BULLET_H,
                                     e.x, e.y, Config.ENEMY_W, Config.ENEMY_H)) {
                            b.alive = false;
                            e.alive = false;
                            players[b.owner - 1].score += 10;
                            GameLog.add("Jogador " + b.owner + " acertou inimigo do grupo " + e.group);
                            maybeDropPowerUp(e);
                            break;
                        }
                    }
                    if (b.alive && boss != null && !boss.entering
                            && overlaps(b.x, b.y, Config.BULLET_W, Config.BULLET_H, boss.x, boss.y, boss.w, boss.h)) {
                        b.alive = false;
                        boss.hp--;
                        players[b.owner - 1].score += Config.BOSS_HIT_SCORE;
                        GameLog.add("Jogador " + b.owner + " acertou o chefão ("
                                + Math.max(0, boss.hp) + "/" + boss.maxHp + ")");
                        if (boss.hp <= 0) defeatBoss(b.owner);
                    }
                } else {
                    for (Player p : players) {
                        if (!p.isAlive() || now < p.invulnerableUntil) continue;
                        if (overlaps(b.x, b.y, Config.BULLET_W, Config.BULLET_H,
                                     p.x, p.y, Config.PLAYER_W, Config.PLAYER_H)) {
                            b.alive = false;
                            damage(p, "tiro inimigo");
                            break;
                        }
                    }
                }
            }
            bullets.removeIf(b -> !b.alive);
            enemies.removeIf(e -> !e.alive);
        }

        // ---- power-ups ----

        private void maybeDropPowerUp(Enemy e) {
            if (rnd.nextDouble() >= Config.POWERUP_DROP_CHANCE) return;
            int type = rnd.nextBoolean() ? Config.POWERUP_RAPID : Config.POWERUP_LIFE;
            powerUps.add(new PowerUp(e.x + Config.ENEMY_W / 2.0 - Config.POWERUP_SIZE / 2.0, e.y, type, 0));
            GameLog.add("Power-up " + (type == Config.POWERUP_RAPID ? "TIRO RAPIDO" : "+1 VIDA") + " caiu");
        }

        void updatePowerUps(double dt) {
            for (PowerUp pu : powerUps) {
                pu.y += Config.POWERUP_SPEED * dt;
                if (pu.y > Config.GAME_H) { pu.alive = false; continue; }
                for (Player p : players) {
                    if (!p.isAlive() || (pu.target != 0 && pu.target != p.id)) continue;
                    if (overlaps(pu.x, pu.y, Config.POWERUP_SIZE, Config.POWERUP_SIZE,
                                 p.x, p.y, Config.PLAYER_W, Config.PLAYER_H)) {
                        pu.alive = false;
                        applyPowerUp(p, pu.type);
                        break;
                    }
                }
            }
            powerUps.removeIf(pu -> !pu.alive);
        }

        private void applyPowerUp(Player p, int type) {
            if (type == Config.POWERUP_RAPID) {
                p.rapidUntil = System.currentTimeMillis() + Config.RAPID_DURATION_MS;
                GameLog.add("Jogador " + p.id + " pegou TIRO RAPIDO");
            } else if (type == Config.POWERUP_LIFE) {
                p.lives = Math.min(Config.MAX_LIVES, p.lives + 1);
                GameLog.add("Jogador " + p.id + " pegou +1 VIDA (vidas: " + p.lives + ")");
            } else {
                p.lives = Math.min(Config.MAX_LIVES, p.lives + Config.BOSS_HEAL_AMOUNT);
                GameLog.add("Jogador " + p.id + " pegou o presente do chefão (vidas: " + p.lives + ")");
            }
        }

        // ---- ondas ----

        void spawnWaveIfCleared() {
            if (gameOver || !enemies.isEmpty() || boss != null) return;
            wave++;
            if (wave % Config.BOSS_EVERY_WAVES == 0) {
                spawnBoss();
                return;
            }
            double startX = (Config.GAME_W - difficulty.perGroup * (Config.ENEMY_W + Config.ENEMY_GAP)) / 2.0;
            for (int g = 0; g < difficulty.groups; g++) {
                groupDir[g] = (g % 2 == 0) ? 1 : -1;
                double y = 40 + g * (Config.ENEMY_H + Config.ENEMY_GAP);
                for (int i = 0; i < difficulty.perGroup; i++) {
                    enemies.add(new Enemy(startX + i * (Config.ENEMY_W + Config.ENEMY_GAP), y, g));
                }
            }
            GameLog.add("Onda " + wave + " criada");
        }
    }

    // ======================================================================== loop sequencial

    static class GameLoop {
        static final String[] STAGES = {
            "1 Jogadores", "2 Inimigos", "3 Chefão", "4 Tiros", "5 Colisões", "6 PowerUps", "7 Ondas"
        };
        final double[] stageMs = new double[STAGES.length];   // duração de cada etapa no último quadro
        double intervalMs;                                    // tempo entre dois quadros
        boolean slowAi;                                       // tecla L

        private final GameState state;
        private final JComponent view;
        private final Timer timer;
        private final long[] nextMove;                        // quando cada grupo anda de novo
        private long last;

        GameLoop(GameState state, JComponent view) {
            this.state = state;
            this.view = view;
            this.nextMove = new long[state.difficulty.groups];
            this.timer = new Timer(Config.FRAME_MS, e -> tick());
        }

        void start() {
            last = System.nanoTime();
            timer.start();
            GameLog.add("Modo SEQUENCIAL: um único loop");
        }

        void stop() { timer.stop(); }

        /** Um quadro do jogo: todas as etapas em sequência. */
        void tick() {
            long frameStart = System.nanoTime();
            intervalMs = (frameStart - last) / 1e6;
            double dt = Math.min(0.05, (frameStart - last) / 1e9);
            last = frameStart;
            long t = frameStart;

            for (Player p : state.players) {
                state.updatePlayer(p, dt);
                state.tryShoot(p);
            }
            t = mark(0, t);

            long nowMs = System.currentTimeMillis();
            for (int g = 0; g < state.difficulty.groups; g++) {
                if (nowMs >= nextMove[g]) {
                    if (slowAi) simulateHeavyWork(Config.SLOW_AI_MS);
                    state.moveGroup(g);
                    state.enemyShoot(g);
                    nextMove[g] = System.currentTimeMillis() + state.groupDelay(g);
                }
            }
            t = mark(1, t);

            state.updateBoss(dt);        t = mark(2, t);
            state.moveBullets(dt);       t = mark(3, t);
            state.checkCollisions();     t = mark(4, t);
            state.updatePowerUps(dt);    t = mark(5, t);
            state.spawnWaveIfCleared();  mark(6, t);

            view.repaint();
        }

        /** Simula um cálculo pesado: ocupa o único fluxo por 'ms' milissegundos. */
        private void simulateHeavyWork(int ms) {
            long end = System.nanoTime() + ms * 1_000_000L;
            while (System.nanoTime() < end) { /* ocupado */ }
        }

        private long mark(int i, long since) {
            long now = System.nanoTime();
            stageMs[i] = (now - since) / 1e6;
            return now;
        }
    }

    // ======================================================================== tela do jogo

    static class GamePanel extends JPanel {
        private final GameState state;
        GameLoop loop;
        Runnable onMenu;

        GamePanel(GameState state) {
            this.state = state;
            setPreferredSize(new Dimension(Config.GAME_W + Config.LOG_W, Config.GAME_H));
            setBackground(Color.BLACK);
            setFocusable(true);
            addKeyListener(new KeyAdapter() {
                @Override public void keyPressed(KeyEvent e)  { handleKey(e.getKeyCode(), true); }
                @Override public void keyReleased(KeyEvent e) { handleKey(e.getKeyCode(), false); }
            });
        }

        private void handleKey(int code, boolean down) {
            Player p1 = state.players[0], p2 = state.players[1];
            switch (code) {
                case KeyEvent.VK_A:     p1.left = down; break;
                case KeyEvent.VK_D:     p1.right = down; break;
                case KeyEvent.VK_SPACE: p1.shooting = down; break;
                case KeyEvent.VK_LEFT:  p2.left = down; break;
                case KeyEvent.VK_RIGHT: p2.right = down; break;
                case KeyEvent.VK_ENTER: p2.shooting = down; break;
                case KeyEvent.VK_L:
                    if (down) {
                        loop.slowAi = !loop.slowAi;
                        GameLog.add("IA lenta " + (loop.slowAi ? "LIGADA" : "desligada"));
                    }
                    break;
                case KeyEvent.VK_H: if (down) GameLog.visible = !GameLog.visible; break;
                case KeyEvent.VK_R: if (down) state.restartIfGameOver(); break;
                case KeyEvent.VK_M: if (down && onMenu != null && state.gameOver) onMenu.run(); break;
                default: break;
            }
        }

        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = (Graphics2D) g0;
            long now = System.currentTimeMillis();
            drawGame(g, now);
            drawSidePanel(g);
        }

        private void drawGame(Graphics2D g, long now) {
            for (Enemy e : state.enemies) {
                g.setColor(Config.GROUP_COLORS[e.group]);
                g.fillRect((int) e.x, (int) e.y, Config.ENEMY_W, Config.ENEMY_H);
                g.fillRect((int) e.x + Config.ENEMY_W / 2 - Config.ENEMY_BEAK_W / 2,
                           (int) e.y + Config.ENEMY_H, Config.ENEMY_BEAK_W, Config.ENEMY_BEAK_H);
            }
            if (state.boss != null) drawBoss(g, state.boss);
            for (Bullet b : state.bullets) {
                g.setColor(b.fromEnemy ? new Color(255, 70, 70) : Color.WHITE);
                g.fillRect((int) b.x, (int) b.y, Config.BULLET_W, Config.BULLET_H);
            }
            g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 13));
            for (PowerUp pu : state.powerUps) drawPowerUp(g, pu);
            for (Player p : state.players) {
                if (!p.isAlive()) continue;
                if (now < p.invulnerableUntil && (now / 120) % 2 == 0) continue; // pisca
                g.setColor(p.color);
                g.fillRect((int) p.x, (int) p.y, Config.PLAYER_W, Config.PLAYER_H);
                g.fillRect((int) p.x + Config.PLAYER_W / 2 - 3, (int) p.y - 8, 6, 8);
            }
            drawHud(g, now);
            if (state.boss != null && state.boss.entering && (now / 300) % 2 == 0) {
                g.setColor(new Color(255, 0, 0, 170));
                g.fillRect(0, 290, Config.GAME_W, 80);
                g.setColor(Color.WHITE);
                g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 36));
                centered(g, "!! ALERTA: CHEFÃO !!", 340);
            }
            if (state.gameOver) drawGameOver(g);
            g.setColor(new Color(60, 60, 60));
            g.drawLine(Config.GAME_W, 0, Config.GAME_W, Config.GAME_H);
        }

        private void drawBoss(Graphics2D g, Boss b) {
            int bx = (int) b.x, by = (int) b.y;
            g.setColor(new Color(200, 120, 240));
            for (int i = 0; i < Config.BOSS_BEAKS; i++) {
                int cx = bx + (int) ((i + 0.5) * b.w / Config.BOSS_BEAKS);
                g.fillRect(cx - Config.BOSS_BEAK_W / 2, by + b.h, Config.BOSS_BEAK_W, Config.BOSS_BEAK_H);
            }
            g.setColor(new Color(130, 50, 180));
            g.fillRect(bx, by, b.w, b.h);
            g.setColor(new Color(80, 25, 120));
            g.fillRect(bx + 10, by + 44, b.w - 20, b.h - 54);
            g.setColor(new Color(255, 60, 60));
            g.fillRect(bx + b.w / 4 - 12, by + 62, 24, 14);
            g.fillRect(bx + 3 * b.w / 4 - 12, by + 62, 24, 14);
            int barX = bx + 10, barY = by + 10, barW = b.w - 20, barH = 12;
            double ratio = Math.max(0, (double) b.hp / b.maxHp);
            g.setColor(new Color(60, 0, 0));
            g.fillRect(barX, barY, barW, barH);
            g.setColor(ratio > 0.5 ? new Color(80, 220, 90) : ratio > 0.25 ? new Color(255, 200, 50)
                                                                           : new Color(255, 70, 70));
            g.fillRect(barX, barY, (int) (barW * ratio), barH);
            g.setColor(Color.WHITE);
            g.drawRect(barX, barY, barW, barH);
            g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
            g.drawString("CHEFÃO  " + Math.max(0, b.hp) + "/" + b.maxHp, barX, barY + barH + 14);
        }

        private void drawPowerUp(Graphics2D g, PowerUp pu) {
            int size = Config.POWERUP_SIZE;
            String label = pu.type == Config.POWERUP_RAPID ? "R" : pu.type == Config.POWERUP_LIFE ? "+" : "+3";
            g.setColor(pu.type == Config.POWERUP_RAPID ? new Color(255, 230, 60)
                     : pu.type == Config.POWERUP_LIFE ? new Color(70, 230, 90) : new Color(255, 120, 190));
            g.fillRoundRect((int) pu.x, (int) pu.y, size, size, 6, 6);
            if (pu.target != 0) {
                g.setColor(state.players[pu.target - 1].color);
                g.setStroke(new BasicStroke(3));
                g.drawRoundRect((int) pu.x - 2, (int) pu.y - 2, size + 4, size + 4, 8, 8);
                g.setStroke(new BasicStroke(1));
            }
            g.setColor(Color.BLACK);
            g.drawString(label, (int) pu.x + (label.length() == 1 ? 5 : 1), (int) pu.y + 14);
        }

        private void drawHud(Graphics2D g, long now) {
            g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 14));
            for (int i = 0; i < state.players.length; i++) {
                Player p = state.players[i];
                int x = 10 + i * 140;
                g.setColor(p.color);
                g.drawString("P" + p.id + ": " + p.score + (p.isAlive() ? "" : " (X)"), x, 18);
                for (int l = 0; l < p.lives; l++) g.fillRect(x + l * 14, 24, 10, 8);
                if (now < p.rapidUntil) {
                    g.setColor(new Color(255, 230, 60));
                    g.drawString("RAPIDO " + ((p.rapidUntil - now) / 1000 + 1) + "s", x, 48);
                }
            }
            g.setColor(Color.WHITE);
            String wave = "Onda " + state.wave + (state.boss != null ? " CHEFÃO" : "");
            g.drawString(wave, Config.GAME_W - g.getFontMetrics().stringWidth(wave) - 10, 18);
        }

        private void drawGameOver(Graphics2D g) {
            g.setColor(new Color(0, 0, 0, 190));
            g.fillRect(0, 0, Config.GAME_W, Config.GAME_H);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 48));
            g.setColor(Color.RED);
            centered(g, "GAME OVER", 240);
            g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 20));
            g.setColor(state.players[0].color);
            centered(g, "P1: " + state.players[0].score + " pontos", 300);
            g.setColor(state.players[1].color);
            centered(g, "P2: " + state.players[1].score + " pontos", 330);
            g.setColor(Color.WHITE);
            long seconds = (state.endMs - state.startMs) / 1000;
            centered(g, "Onda alcançada: " + state.wave + "   Tempo: " + seconds + "s", 370);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));
            g.setColor(new Color(255, 230, 60));
            centered(g, "R = reiniciar     M = menu", 430);
        }

        private void centered(Graphics2D g, String text, int y) {
            g.drawString(text, (Config.GAME_W - g.getFontMetrics().stringWidth(text)) / 2, y);
        }

        /** Painel lateral: modo, tempo de cada etapa do loop e log. */
        private void drawSidePanel(Graphics2D g) {
            int x = Config.GAME_W + 10, y = 20;
            g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 13));
            g.setColor(Color.WHITE);
            g.drawString("MODO: SEQUENCIAL  |  " + state.difficulty.label.toUpperCase(), x, y); y += 18;
            g.drawString("IA lenta: " + (loop != null && loop.slowAi ? "SIM" : "não"), x, y); y += 18;
            g.setColor(Color.GRAY);
            g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
            g.drawString("[L] IA lenta  [H] log  [R] reiniciar  [M] menu", x, y); y += 13;
            g.drawString("P1: A/D + Espaço   P2: setas + Enter", x, y); y += 20;

            if (loop != null) {
                g.setColor(Color.WHITE);
                g.drawString(String.format("ETAPAS (intervalo entre quadros: %.0f ms)", loop.intervalMs), x, y);
                y += 15;
                for (int i = 0; i < GameLoop.STAGES.length; i++) {
                    g.drawString(String.format("%-14s %8.2f ms", GameLoop.STAGES[i], loop.stageMs[i]), x, y);
                    y += 13;
                }
            }

            if (!GameLog.visible) return;
            y += 10;
            g.setColor(Color.WHITE);
            g.drawString("LOG:", x, y); y += 15;
            g.setColor(Color.LIGHT_GRAY);
            for (String line : GameLog.lines) {
                g.drawString(line, x, y);
                y += 13;
            }
        }
    }

    // ======================================================================== menu

    static final class Menu {
        private static final Color BG = new Color(18, 18, 30);
        private static Difficulty difficulty = Difficulty.NORMAL;

        static void show() {
            JFrame frame = new JFrame("Space Invaders Cooperativo");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

            JPanel root = new JPanel(new BorderLayout());
            root.setBackground(BG);

            JPanel top = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 12));
            top.setOpaque(false);
            HangerButton hanger = new HangerButton();
            top.add(hanger);
            root.add(top, BorderLayout.NORTH);

            JPanel center = new JPanel();
            center.setOpaque(false);
            center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));
            center.add(label("SPACE INVADERS", 32, Color.WHITE, true));
            center.add(label("COOPERATIVO  -  SEQUENCIAL", 18, new Color(255, 230, 60), true));
            center.add(Box.createRigidArea(new Dimension(0, 12)));
            ShipPreview preview = new ShipPreview();
            center.add(preview);
            center.add(Box.createRigidArea(new Dimension(0, 16)));

            JButton play = button("JOGAR");
            JButton diff = button(diffText());
            JButton quit = button("SAIR");
            play.addActionListener(e -> { frame.dispose(); startGame(difficulty); });
            diff.addActionListener(e -> {
                difficulty = (difficulty == Difficulty.NORMAL) ? Difficulty.HARD : Difficulty.NORMAL;
                diff.setText(diffText());
            });
            quit.addActionListener(e -> System.exit(0));
            hanger.addActionListener(e -> {
                new SkinDialog(frame).setVisible(true);
                preview.repaint();
            });

            for (JButton b : new JButton[] { play, diff, quit }) {
                center.add(b);
                center.add(Box.createRigidArea(new Dimension(0, 10)));
            }
            center.add(label("Difícil: mais inimigos e tiros mais rápidos", 12, Color.GRAY, false));
            center.add(Box.createRigidArea(new Dimension(0, 6)));
            center.add(label("P1: A/D + Espaço     P2: setas + Enter", 12, Color.GRAY, false));
            root.add(center, BorderLayout.CENTER);

            frame.setContentPane(root);
            frame.setSize(430, 640);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        }

        private static String diffText() {
            return "Dificuldade: " + difficulty.label.toUpperCase();
        }

        static JButton button(String text) {
            JButton b = new JButton(text);
            b.setAlignmentX(Component.CENTER_ALIGNMENT);
            b.setMaximumSize(new Dimension(320, 46));
            b.setPreferredSize(new Dimension(320, 46));
            b.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
            b.setFocusPainted(false);
            return b;
        }

        static JLabel label(String text, int size, Color color, boolean bold) {
            JLabel l = new JLabel(text);
            l.setAlignmentX(Component.CENTER_ALIGNMENT);
            l.setFont(new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size));
            l.setForeground(color);
            return l;
        }
    }

    private static void drawShip(Graphics2D g, int x, int y, int w, int h, Color color) {
        g.setColor(color);
        g.fillRect(x, y + h / 3, w, h - h / 3);
        g.fillRect(x + w / 2 - w / 12, y, w / 6, h / 3 + 1);
    }

    /** Botão com um cabide desenhado (abre a escolha de skins). */
    static class HangerButton extends JButton {
        HangerButton() {
            setPreferredSize(new Dimension(52, 52));
            setToolTipText("Skins");
            setFocusPainted(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setRolloverEnabled(true);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight(), cx = w / 2;
            g.setColor(getModel().isRollover() ? new Color(80, 80, 105) : new Color(45, 45, 65));
            g.fillRoundRect(0, 0, w - 1, h - 1, 14, 14);
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.drawArc(cx - 4, 8, 8, 8, 0, 270);
            g.drawLine(cx, 16, cx, 22);
            g.drawLine(cx, 22, 8, h - 12);
            g.drawLine(cx, 22, w - 8, h - 12);
            g.drawLine(8, h - 12, w - 8, h - 12);
            g.dispose();
        }
    }

    static class ShipPreview extends JComponent {
        ShipPreview() {
            setPreferredSize(new Dimension(300, 70));
            setMaximumSize(new Dimension(300, 70));
            setAlignmentX(Component.CENTER_ALIGNMENT);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 13));
            for (int p = 1; p <= 2; p++) {
                int x = (p == 1) ? 60 : 190;
                drawShip(g, x, 18, 50, 28, Skins.colorOf(p));
                g.setColor(Color.WHITE);
                g.drawString("P" + p, x + 17, 64);
            }
        }
    }

    static class SkinDialog extends JDialog {
        SkinDialog(JFrame owner) {
            super(owner, "Skins", true);
            JPanel content = new JPanel();
            content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
            content.setBackground(Menu.BG);
            content.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
            content.add(Menu.label("Escolha a cor de cada nave", 16, Color.WHITE, true));
            content.add(Menu.label("(os dois jogadores não podem usar a mesma cor)", 11, Color.GRAY, false));
            content.add(Box.createRigidArea(new Dimension(0, 10)));
            for (int p = 1; p <= 2; p++) {
                content.add(Menu.label("Jogador " + p, 14, Color.WHITE, true));
                JPanel row = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 6));
                row.setOpaque(false);
                for (int i = 0; i < Skins.PALETTE.length; i++) row.add(new Swatch(p, i, this));
                content.add(row);
            }
            JButton close = Menu.button("FECHAR");
            close.addActionListener(e -> dispose());
            content.add(Box.createRigidArea(new Dimension(0, 8)));
            content.add(close);
            setContentPane(content);
            setSize(480, 340);
            setLocationRelativeTo(owner);
        }
    }

    static class Swatch extends JComponent {
        private final int player, idx;

        Swatch(int player, int idx, Window dialog) {
            this.player = player;
            this.idx = idx;
            setPreferredSize(new Dimension(46, 46));
            setToolTipText(Skins.NAMES[idx]);
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) {
                    Skins.select(Swatch.this.player, Swatch.this.idx);
                    dialog.repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            boolean taken = Skins.takenByOther(player, idx);
            g.setColor(new Color(35, 35, 52));
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            if (taken) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.25f));
            drawShip(g, 9, 9, 28, 26, Skins.PALETTE[idx]);
            g.setComposite(AlphaComposite.SrcOver);
            if (taken) {
                g.setColor(new Color(200, 200, 200));
                g.setStroke(new BasicStroke(2));
                g.drawLine(10, 10, getWidth() - 11, getHeight() - 11);
                g.drawLine(getWidth() - 11, 10, 10, getHeight() - 11);
            }
            if (Skins.indexOf(player) == idx) {
                g.setColor(Color.WHITE);
                g.setStroke(new BasicStroke(3));
                g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 10, 10);
            }
            g.dispose();
        }
    }
}
