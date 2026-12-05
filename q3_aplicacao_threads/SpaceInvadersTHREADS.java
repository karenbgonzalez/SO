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

/**
 * Space Invaders Cooperativo - VERSÃO COM THREADS
 *
 * Compilar:  javac -encoding UTF-8 Main.java
 * Executar:  java Main
 *
 * Organização do arquivo (de cima para baixo):
 *   Main            : ponto de entrada; monta estado + motor + janela
 *   MenuScreen      : menu inicial e escolha de skins
 *   Config          : constantes do jogo
 *   Difficulty      : parâmetros de NORMAL / DIFÍCIL
 *   Skins           : cores das naves
 *   GameLog         : log de eventos (painel lateral + console)
 *   Player, Enemy, Bullet, PowerUp, Boss : entidades
 *   GameState       : estado compartilhado + regras (região crítica, synchronized)
 *   ThreadedEngine  : cria e controla todas as threads do jogo
 *   GamePanel       : desenho e teclado
 */

public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(MenuScreen::show);
    }

    /** Monta estado + motor + janela e inicia o jogo (chamado pelo menu, na EDT). */
    static void startGame(Difficulty difficulty) {
        GameLog.clear();
        GameState state = new GameState(difficulty, Skins.colorOf(1), Skins.colorOf(2));
        ThreadedEngine engine = new ThreadedEngine(state);
        GamePanel panel = new GamePanel(state, engine, "COM THREADS");

        JFrame frame = new JFrame("Space Invaders Cooperativo - SO TP2");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setResizable(false);
        frame.add(panel);
        frame.pack();
        frame.setLocationRelativeTo(null);

        // Tecla M no game over: para as threads, fecha a janela e volta ao menu
        panel.setOnMenu(() -> {
            engine.stop();
            frame.dispose();
            MenuScreen.show();
        });

        frame.setVisible(true);
        panel.requestFocusInWindow();
        engine.start(panel); // só inicia depois da janela existir
    }
}

/**
 * MenuScreen: menu inicial (JOGAR, dificuldade, SAIR) e o botão
 * de skins (ícone de cabide) no canto superior direito.
 *
 * Contém também as peças visuais do menu:
 *   - HangerButton : botão quadrado com o desenho de um cabide
 *   - SkinDialog   : janela onde cada jogador escolhe a cor da nave
 *   - Swatch       : quadradinho de cor (mini nave) clicável
 *   - ShipPreview  : mostra as duas naves com as cores atuais
 */
final class MenuScreen {
    private MenuScreen() {}

    private static final Color BG = new Color(18, 18, 30);

    // Escolhas lembradas enquanto o programa estiver aberto
    private static Difficulty difficulty = Difficulty.NORMAL;

    /** Abre a janela do menu (chamar na EDT). */
    static void show() {
        JFrame frame = new JFrame("Space Invaders Cooperativo");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BG);

        // --- barra superior com o botão de skins (cabide) ---
        JPanel top = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 12));
        top.setOpaque(false);
        HangerButton hanger = new HangerButton();
        top.add(hanger);
        root.add(top, BorderLayout.NORTH);

        // --- centro: título, prévia das naves e botões ---
        JPanel center = new JPanel();
        center.setOpaque(false);
        center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));

        center.add(label("SPACE INVADERS", 32, Color.WHITE, true));
        center.add(label("COOPERATIVO  -  COM THREADS", 18, new Color(255, 230, 60), true));
        center.add(Box.createRigidArea(new Dimension(0, 12)));
        ShipPreview preview = new ShipPreview();
        center.add(preview);
        center.add(Box.createRigidArea(new Dimension(0, 16)));

        JButton play = button("JOGAR");
        JButton diffBtn = button(diffText());
        JButton quit = button("SAIR");

        play.addActionListener(e -> { frame.dispose(); Main.startGame(difficulty); });
        diffBtn.addActionListener(e -> {
            difficulty = (difficulty == Difficulty.NORMAL) ? Difficulty.HARD : Difficulty.NORMAL;
            diffBtn.setText(diffText());
        });
        quit.addActionListener(e -> System.exit(0));
        hanger.addActionListener(e -> {
            new SkinDialog(frame).setVisible(true); // modal: espera fechar
            preview.repaint();
        });

        for (JButton b : new JButton[] { play, diffBtn, quit }) {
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

    private static JButton button(String text) {
        JButton b = new JButton(text);
        b.setAlignmentX(Component.CENTER_ALIGNMENT);
        b.setMaximumSize(new Dimension(320, 46));
        b.setPreferredSize(new Dimension(320, 46));
        b.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        b.setFocusPainted(false);
        return b;
    }

    private static JLabel label(String text, int size, Color color, boolean bold) {
        JLabel l = new JLabel(text);
        l.setAlignmentX(Component.CENTER_ALIGNMENT);
        l.setFont(new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size));
        l.setForeground(color);
        return l;
    }

    // peças visuais

    /** Desenha uma naveziha (corpo + canhão) na cor dada, com o canto superior esquerdo em (x, y). */
    private static void drawShip(Graphics2D g, int x, int y, int w, int h, Color color) {
        g.setColor(color);
        g.fillRect(x, y + h / 3, w, h - h / 3);                       // corpo
        g.fillRect(x + w / 2 - w / 12, y, w / 6, h / 3 + 1);          // canhão
    }

    /** Botão quadrado com um cabide desenhado (abre a escolha de skins). */
    private static class HangerButton extends JButton {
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
            g.drawArc(cx - 4, 8, 8, 8, 0, 270);                       // gancho
            g.drawLine(cx, 16, cx, 22);                               // haste
            g.drawLine(cx, 22, 8, h - 12);                            // lado esquerdo
            g.drawLine(cx, 22, w - 8, h - 12);                        // lado direito
            g.drawLine(8, h - 12, w - 8, h - 12);                     // base
            g.dispose();
        }
    }

    /** Prévia: as duas naves com as cores atuais. */
    private static class ShipPreview extends JComponent {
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

    /** Janela de escolha de skins: uma linha de cores para cada jogador. */
    private static class SkinDialog extends JDialog {
        SkinDialog(JFrame owner) {
            super(owner, "Skins", true);
            JPanel content = new JPanel();
            content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
            content.setBackground(BG);
            content.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));

            content.add(label("Escolha a cor de cada nave", 16, Color.WHITE, true));
            content.add(label("(os dois jogadores não podem usar a mesma cor)", 11, Color.GRAY, false));
            content.add(Box.createRigidArea(new Dimension(0, 10)));

            for (int p = 1; p <= 2; p++) {
                JLabel who = label("Jogador " + p, 14, Color.WHITE, true);
                content.add(who);
                JPanel row = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 6));
                row.setOpaque(false);
                for (int i = 0; i < Skins.PALETTE.length; i++) row.add(new Swatch(p, i, this));
                content.add(row);
            }

            JButton close = button("FECHAR");
            close.addActionListener(e -> dispose());
            content.add(Box.createRigidArea(new Dimension(0, 8)));
            content.add(close);

            setContentPane(content);
            setSize(480, 340);
            setLocationRelativeTo(owner);
        }
    }

    /** Quadradinho de cor (mini nave). Cinza com X quando o outro jogador já usa a cor. */
    private static class Swatch extends JComponent {
        private final int player, idx;

        Swatch(int player, int idx, Window dialog) {
            this.player = player;
            this.idx = idx;
            setPreferredSize(new Dimension(46, 46));
            setToolTipText(Skins.NAMES[idx]);
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) {
                    if (Skins.select(Swatch.this.player, Swatch.this.idx)) dialog.repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            boolean taken = Skins.takenByOther(player, idx);
            boolean selected = Skins.indexOf(player) == idx;

            g.setColor(new Color(35, 35, 52));
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            if (taken) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.25f));
            drawShip(g, 9, 9, 28, 26, Skins.PALETTE[idx]);
            g.setComposite(AlphaComposite.SrcOver);
            if (taken) { // em uso pelo outro jogador
                g.setColor(new Color(200, 200, 200));
                g.setStroke(new BasicStroke(2));
                g.drawLine(10, 10, getWidth() - 11, getHeight() - 11);
                g.drawLine(getWidth() - 11, 10, 10, getHeight() - 11);
            }
            if (selected) { // moldura branca na cor escolhida
                g.setColor(Color.WHITE);
                g.setStroke(new BasicStroke(3));
                g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 10, 10);
            }
            g.dispose();
        }
    }
}

/**
 * Config: constantes do jogo num lugar só.
 * Para ajustar velocidades, tamanhos, chefão etc., mexa AQUI.
 * (Valores que mudam com a dificuldade ficam em Difficulty.java.)
 */
final class Config {
    private Config() {}

    // ---- Janela ----
    static final int GAME_W = 600;   // largura da área de jogo (px)
    static final int GAME_H = 640;   // altura da área de jogo (px)
    static final int LOG_W  = 400;   // largura do painel lateral (log + threads)
    static final int FRAME_MS = 16;  // intervalo alvo de cada "quadro" (~60 FPS)

    // ---- Jogadores ----
    static final int    PLAYER_W = 40;
    static final int    PLAYER_H = 20;
    static final double PLAYER_SPEED = 300;      // pixels por segundo
    static final long   SHOT_COOLDOWN_MS = 300;  // tempo mínimo entre tiros (normal)
    static final int    START_LIVES = 3;         // vidas iniciais de cada jogador
    static final int    MAX_LIVES = 6;           // limite de vidas (power-ups não passam disso)
    static final long   INVULN_MS = 1500;        // invulnerabilidade após levar dano (nave pisca)

    // ---- Tiros ----
    static final int    BULLET_W = 4;
    static final int    BULLET_H = 12;
    static final double BULLET_SPEED = 500;        // tiro do jogador (px/s)
    static final double ENEMY_BULLET_SPEED = 260;  // tiro inimigo (px/s), multiplicado pela dificuldade

    // ---- Inimigos comuns ----
    static final int MAX_GROUPS = 5;             // maior nº de grupos (fileiras) entre as dificuldades
    static final int ENEMY_W = 32;
    static final int ENEMY_H = 20;
    static final int ENEMY_GAP = 14;             // espaço entre inimigos
    static final int ENEMY_STEP = 10;            // pixels andados por passo horizontal
    static final int ENEMY_DROP = 18;            // pixels que a fileira desce ao bater na borda
    static final int ENEMY_BEAK_W = 6;           // "biquinho" (canhão) desenhado embaixo do inimigo
    static final int ENEMY_BEAK_H = 6;
    // Intervalo (ms) entre passos de cada grupo. Valores diferentes => threads em ritmos diferentes.
    static final int[] GROUP_DELAY_MS = { 500, 420, 350, 280, 240 };
    static final Color[] GROUP_COLORS = {
        new Color(255, 90, 90), new Color(255, 220, 80), new Color(120, 230, 120),
        new Color(190, 130, 255), new Color(255, 130, 170)
    };

    // ---- Chefão ----
    static final int    BOSS_EVERY_WAVES = 10;    // aparece nas ondas 10, 20, 30...
    static final int    BOSS_BASE_HP = 100;       // vida do 1º chefão (normal)
    static final int    BOSS_HP_PER_BOSS = 30;    // vida extra a cada chefão seguinte
    static final int    BOSS_BEAKS = 5;           // nº de biquinhos (canhões) embaixo
    static final int    BOSS_BEAK_W = 10;
    static final int    BOSS_BEAK_H = 8;
    static final double BOSS_TOP_Y = 40;          // altura final do chefão (igual ao topo de uma onda)
    static final double BOSS_ENTER_SPEED = 60;    // velocidade da descida de entrada (px/s) - alerta aparece nela
    static final double BOSS_SPEED = 80;          // velocidade horizontal (px/s)
    static final int    BOSS_DROP = 14;           // quanto desce ao bater na borda
    static final int    BOSS_HIT_SCORE = 5;       // pontos por acerto no chefão
    static final int    BOSS_KILL_SCORE = 200;    // bônus por derrotá-lo

    // ---- Power-ups ----
    static final int POWERUP_RAPID = 0;          // tipos de power-up
    static final int POWERUP_LIFE  = 1;
    static final int POWERUP_BOSS_HEAL = 2;      // especial do chefão: restaura vidas só do jogador-alvo
    static final int BOSS_HEAL_AMOUNT = 3;
    static final double POWERUP_DROP_CHANCE = 0.15; // chance de um inimigo morto soltar power-up
    static final double POWERUP_SPEED = 120;        // velocidade de queda (px/s)
    static final int    POWERUP_SIZE = 18;
    static final long   RAPID_DURATION_MS = 8000;   // duração do tiro rápido
    static final long   RAPID_COOLDOWN_MS = 120;    // cooldown com tiro rápido

    // ---- Demonstração das threads ----
    /**
     * Custo simulado (ms) da "IA" de cada grupo de inimigos a cada passo.
     * 0 = desligado. Tecla L liga/desliga (150 ms).
     * Como cada grupo tem sua própria thread, só o grupo em questão fica lento;
     * o resto do jogo continua fluido.
     * volatile porque é lida por várias threads e escrita pela thread de eventos (EDT).
     */
    static volatile int aiCostMs = 0;
}

/**
 * Difficulty: parâmetros que mudam entre NORMAL e DIFÍCIL.
 * Para criar outra dificuldade, basta adicionar uma linha aqui (e um botão no menu).
 */
enum Difficulty {
    //        nome      grupos  inim/grupo  chanceTiro  fatorAtraso  fatorVelTiro  fatorVidaBoss  msTiroBoss  biquinhos/rajada
    NORMAL("Normal",    4,      8,          0.15,       1.00,        1.00,         1.0,           1000,       2),
    HARD  ("Difícil",   5,      11,         0.35,       0.75,        1.25,         1.5,           650,        3);

    final String label;
    final int groups;               // nº de fileiras = nº de threads de inimigos (máx. Config.MAX_GROUPS)
    final int perGroup;             // inimigos por fileira
    final double shootChance;       // chance de o grupo atirar a cada passo
    final double delayFactor;       // multiplica o intervalo entre passos (menor = inimigos mais rápidos)
    final double bulletSpeedFactor; // multiplica a velocidade dos tiros inimigos
    final double bossHpFactor;      // multiplica a vida do chefão
    final int bossShootMs;          // intervalo entre rajadas do chefão
    final int bossBeaksPerVolley;   // quantos biquinhos do chefão disparam por rajada

    Difficulty(String label, int groups, int perGroup, double shootChance, double delayFactor,
               double bulletSpeedFactor, double bossHpFactor, int bossShootMs, int bossBeaksPerVolley) {
        this.label = label; this.groups = groups; this.perGroup = perGroup;
        this.shootChance = shootChance; this.delayFactor = delayFactor;
        this.bulletSpeedFactor = bulletSpeedFactor; this.bossHpFactor = bossHpFactor;
        this.bossShootMs = bossShootMs; this.bossBeaksPerVolley = bossBeaksPerVolley;
    }
}

/**
 * Skins: paleta de cores das naves e a escolha atual de cada jogador.
 * Por enquanto a skin é só a cor. Regra: os dois jogadores NÃO podem usar a mesma cor.
 * (Os valores ficam em campos estáticos para valerem entre uma partida e outra.)
 */
final class Skins {
    private Skins() {}

    static final Color[] PALETTE = {
        new Color(80, 220, 255),   // ciano
        new Color(255, 170, 60),   // laranja
        new Color(110, 230, 110),  // verde
        new Color(255, 90, 200),   // rosa
        new Color(255, 230, 60),   // amarelo
        new Color(235, 235, 235),  // branco
        new Color(255, 100, 100),  // vermelho
        new Color(110, 130, 255)   // azul
    };
    static final String[] NAMES = { "Ciano", "Laranja", "Verde", "Rosa", "Amarelo", "Branco", "Vermelho", "Azul" };

    /** Índice da cor escolhida por cada jogador (posição 0 = jogador 1, 1 = jogador 2). */
    private static final int[] chosen = { 0, 1 };

    static Color colorOf(int player) { return PALETTE[chosen[player - 1]]; }

    static int indexOf(int player) { return chosen[player - 1]; }

    /** A cor idx já está em uso pelo OUTRO jogador? */
    static boolean takenByOther(int player, int idx) {
        return chosen[2 - player] == idx; // jogador 1 -> posição 1; jogador 2 -> posição 0
    }

    /** Tenta escolher a cor idx para o jogador. Retorna false se o outro jogador já usa essa cor. */
    static boolean select(int player, int idx) {
        if (takenByOther(player, idx)) return false;
        chosen[player - 1] = idx;
        return true;
    }
}

/**
 * GameLog: registro de eventos exibido no painel lateral e no console.
 * É o que deixa as threads "visíveis" (o enunciado pede muitos prints).
 * Todos os métodos são synchronized: várias threads escrevem ao mesmo tempo.
 */
final class GameLog {
    private GameLog() {}

    private static final int MAX_LINES = 22;                        // linhas mantidas no painel
    private static final LinkedList<String[]> lines = new LinkedList<>(); // cada item = {thread, mensagem}
    static volatile boolean visible = true;                         // tecla H liga/desliga o painel

    /** Registra uma mensagem. Passe Thread.currentThread().getName() como 'thread'. */
    static synchronized void add(String thread, String msg) {
        lines.addLast(new String[] { thread, msg });
        while (lines.size() > MAX_LINES) lines.removeFirst();
        System.out.println("[" + thread + "] " + msg);              // também vai para o console
    }

    /** Limpa o painel (usado ao começar uma nova partida pelo menu). */
    static synchronized void clear() {
        lines.clear();
    }

    /** Cópia das linhas atuais (a renderização usa isto sem segurar o lock por muito tempo). */
    static synchronized List<String[]> snapshot() {
        return new ArrayList<>(lines);
    }
}

/** Jogador: nave controlada pelo teclado. As flags são escritas pela EDT e lidas pelas threads de jogo. */
class Player {
    final int id;              // 1 ou 2
    final Color color;
    final double startX;       // posição inicial (usada no reinício)
    double x, y;               // canto superior esquerdo
    int score = 0;
    int lives = Config.START_LIVES;
    long invulnerableUntil = 0; // instante (ms) até o qual não leva dano
    long rapidUntil = 0;        // instante (ms) até o qual o tiro rápido vale

    // volatile: a thread de eventos do Swing escreve, a thread do jogador lê.
    volatile boolean left, right, shooting;
    long lastShot = 0;         // instante (ms) do último tiro, para o cooldown

    Player(int id, double x, double y, Color color) {
        this.id = id; this.x = x; this.startX = x; this.y = y; this.color = color;
    }

    boolean isAlive() { return lives > 0; }

    /** Volta ao estado inicial (usado ao reiniciar). Não mexe nas teclas pressionadas. */
    void reset() {
        x = startX; score = 0; lives = Config.START_LIVES;
        invulnerableUntil = 0; rapidUntil = 0; lastShot = 0;
    }
}

/** Inimigo: pertence a um grupo (fileira). Quem move é a thread do grupo. */
class Enemy {
    double x, y;
    final int group;
    boolean alive = true;

    Enemy(double x, double y, int group) { this.x = x; this.y = y; this.group = group; }
}

/**
 * Tiro. vy negativo = sobe (jogador), positivo = desce (inimigo ou chefão).
 * owner = id do jogador (tiro do jogador) ou índice do grupo (tiro inimigo; -1 = chefão).
 */
class Bullet {
    double x, y, vy;
    final int owner;
    final boolean fromEnemy;
    boolean alive = true;

    Bullet(double x, double y, double vy, int owner, boolean fromEnemy) {
        this.x = x; this.y = y; this.vy = vy; this.owner = owner; this.fromEnemy = fromEnemy;
    }
}

/**
 * Power-up que cai. type = Config.POWERUP_RAPID / POWERUP_LIFE / POWERUP_BOSS_HEAL.
 * target = 0 (qualquer jogador pode pegar) ou o id do único jogador que pode pegar (especial do chefão).
 */
class PowerUp {
    double x, y;
    final int type;
    final int target;
    boolean alive = true;

    PowerUp(double x, double y, int type) { this(x, y, type, 0); }

    PowerUp(double x, double y, int type, int target) {
        this.x = x; this.y = y; this.type = type; this.target = target;
    }
}

/** Chefão: nave grande com vários biquinhos e barra de vida. Só existe em ondas múltiplas de 10. */
class Boss {
    double x, y;
    final int w, h;
    final int maxHp;
    int hp;
    int dir = 1;                // +1 direita, -1 esquerda
    boolean entering = true;    // true enquanto desce até a posição (invulnerável + alerta na tela)
    long lastShot = 0;          // instante da última rajada

    Boss(double x, double y, int w, int h, int hp) {
        this.x = x; this.y = y; this.w = w; this.h = h; this.maxHp = hp; this.hp = hp;
    }
}

/**
 * GameState: TODO o estado compartilhado do jogo + as regras (mover, colidir, spawn).
 *
 * CONCEITO DE SO: este objeto é a "região crítica". Várias threads (jogadores, grupos
 * de inimigos, chefão, tiros, colisões, power-ups, renderização) acessam as mesmas listas.
 * Sem exclusão mútua teríamos condições de corrida (ConcurrentModificationException,
 * inimigo morto duas vezes, vida perdida duas vezes, etc.). Por isso todos os métodos
 * que mexem no estado são 'synchronized' (monitor = o próprio GameState).
 *
 * Também usamos wait()/notifyAll() (variável de condição): a thread de ondas
 * dorme até a onda acabar (ou até o jogo ser reiniciado).
 *
 * REGRA DE OURO: nunca fazer Thread.sleep() dentro de um método synchronized,
 * senão todas as outras threads ficam bloqueadas esperando o lock.
 */
class GameState {
    final Difficulty difficulty;
    final Player[] players;
    final List<Enemy> enemies = new ArrayList<>();
    final List<Bullet> bullets = new ArrayList<>();
    final List<PowerUp> powerUps = new ArrayList<>();
    Boss boss = null;                                        // null = não há chefão agora
    private final int[] groupDir = new int[Config.MAX_GROUPS]; // direção de cada grupo: +1 direita, -1 esquerda
    private final Random rnd = new Random();

    int wave = 0;
    boolean gameOver = false;
    long startMs, endMs;             // início e fim da partida (para mostrar o tempo jogado)
    volatile boolean running = true; // volatile: lida em loops fora do lock

    /** c1 e c2 = cores (skins) escolhidas no menu para os jogadores 1 e 2. */
    GameState(Difficulty difficulty, Color c1, Color c2) {
        this.difficulty = difficulty;
        double y = Config.GAME_H - 50;
        players = new Player[] {
            new Player(1, Config.GAME_W / 3.0 - Config.PLAYER_W / 2.0, y, c1),
            new Player(2, 2 * Config.GAME_W / 3.0 - Config.PLAYER_W / 2.0, y, c2)
        };
        startMs = System.currentTimeMillis();
    }

    // ------------------------------------------------------------------ reinício

    /** Reinicia a partida se ela terminou (mesma dificuldade e mesmas skins). Chamado pela tecla R. */
    synchronized void restartIfGameOver() {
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
        GameLog.add(Thread.currentThread().getName(), "Jogo REINICIADO");
        notifyAll(); // acorda a thread de ondas, que vai criar a onda 1
    }

    synchronized boolean isGameOver() { return gameOver; }

    // ------------------------------------------------------------------ jogadores

    /** Move a nave conforme as teclas pressionadas. dt = segundos desde a última chamada. */
    synchronized void updatePlayer(Player p, double dt) {
        if (gameOver || !p.isAlive()) return;
        double dir = (p.right ? 1 : 0) - (p.left ? 1 : 0);
        p.x += dir * Config.PLAYER_SPEED * dt;
        p.x = Math.max(0, Math.min(Config.GAME_W - Config.PLAYER_W, p.x)); // limita às bordas
    }

    /** Dispara se a tecla estiver pressionada e o cooldown já passou (menor com tiro rápido). */
    synchronized void tryShoot(Player p) {
        if (gameOver || !p.isAlive() || !p.shooting) return;
        long now = System.currentTimeMillis();
        long cooldown = (now < p.rapidUntil) ? Config.RAPID_COOLDOWN_MS : Config.SHOT_COOLDOWN_MS;
        if (now - p.lastShot < cooldown) return;
        p.lastShot = now;
        bullets.add(new Bullet(p.x + Config.PLAYER_W / 2.0 - Config.BULLET_W / 2.0,
                               p.y, -Config.BULLET_SPEED, p.id, false));
        GameLog.add(Thread.currentThread().getName(), "Jogador " + p.id + " atirou");
    }

    /** Tira 1 vida do jogador. (Quem chama decide se respeita a invulnerabilidade.) */
    private void damage(Player p, String cause) {
        p.lives--;
        p.invulnerableUntil = System.currentTimeMillis() + Config.INVULN_MS;
        GameLog.add(Thread.currentThread().getName(),
                "Jogador " + p.id + " levou dano (" + cause + "), vidas: " + p.lives);
        if (p.lives <= 0) GameLog.add(Thread.currentThread().getName(), "Jogador " + p.id + " ELIMINADO");
        checkGameOver();
    }

    /** O jogo só termina quando OS DOIS jogadores estão sem vidas. */
    private void checkGameOver() {
        if (gameOver) return;
        for (Player p : players) if (p.isAlive()) return;
        gameOver = true;
        endMs = System.currentTimeMillis();
        GameLog.add(Thread.currentThread().getName(), "GAME OVER: os dois jogadores foram eliminados");
        notifyAll();
    }

    /** A onda acabou? (sem inimigos comuns e sem chefão) */
    private boolean waveCleared() { return enemies.isEmpty() && boss == null; }

    // ------------------------------------------------------------------ inimigos

    /** Intervalo entre passos de um grupo; diminui a cada onda e na dificuldade difícil. */
    synchronized int groupDelay(int g) {
        double waveFactor = Math.max(0.35, 1.0 - 0.12 * (wave - 1));
        return (int) (Config.GROUP_DELAY_MS[g] * difficulty.delayFactor * waveFactor);
    }

    /**
     * Dá UM passo no grupo g: anda na horizontal; se encostar na borda, inverte a direção
     * e a fileira inteira desce. Se a fileira chegar na linha das naves ("invasão"), o grupo
     * é removido e cada jogador vivo perde 1 vida.
     * Chamado pela thread do grupo.
     */
    synchronized void moveGroup(int g) {
        if (gameOver) return;
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        boolean any = false;
        for (Enemy e : enemies) {
            if (e.group != g) continue;
            any = true;
            minX = Math.min(minX, e.x);
            maxX = Math.max(maxX, e.x + Config.ENEMY_W);
        }
        if (!any) return; // grupo vazio (todos derrotados)

        int dir = groupDir[g];
        boolean hitEdge = (dir > 0 && maxX + Config.ENEMY_STEP > Config.GAME_W)
                       || (dir < 0 && minX - Config.ENEMY_STEP < 0);
        if (hitEdge) {
            groupDir[g] = -dir; // inverte
            boolean invaded = false;
            for (Enemy e : enemies) {
                if (e.group != g) continue;
                e.y += Config.ENEMY_DROP;
                if (e.y + Config.ENEMY_H >= players[0].y) invaded = true;
            }
            GameLog.add(Thread.currentThread().getName(), "Grupo " + g + " desceu");
            if (invaded) {
                enemies.removeIf(e -> e.group == g);
                GameLog.add(Thread.currentThread().getName(), "Grupo " + g + " INVADIU a base!");
                for (Player p : players) if (p.isAlive()) damage(p, "invasão");
                if (waveCleared()) notifyAll();
            }
        } else {
            for (Enemy e : enemies) if (e.group == g) e.x += dir * Config.ENEMY_STEP;
        }
    }

    /**
     * O grupo g PODE atirar (sorteio com a chance da dificuldade): um inimigo
     * aleatório do grupo dispara pelo "biquinho". Chamado logo depois de moveGroup.
     */
    synchronized void enemyShoot(int g) {
        if (gameOver || rnd.nextDouble() >= difficulty.shootChance) return;
        List<Enemy> group = new ArrayList<>();
        for (Enemy e : enemies) if (e.group == g) group.add(e);
        if (group.isEmpty()) return;
        Enemy shooter = group.get(rnd.nextInt(group.size()));
        bullets.add(new Bullet(shooter.x + Config.ENEMY_W / 2.0 - Config.BULLET_W / 2.0,
                               shooter.y + Config.ENEMY_H + Config.ENEMY_BEAK_H,
                               Config.ENEMY_BULLET_SPEED * difficulty.bulletSpeedFactor, g, true));
        GameLog.add(Thread.currentThread().getName(), "Grupo " + g + " atirou");
    }

    // ------------------------------------------------------------------ chefão

    /** Cria o chefão: mesmo tamanho de uma onda normal, começando ACIMA da tela (desce com alerta). */
    private void spawnBoss() {
        int w = difficulty.perGroup * (Config.ENEMY_W + Config.ENEMY_GAP) - Config.ENEMY_GAP;
        int h = difficulty.groups * (Config.ENEMY_H + Config.ENEMY_GAP) - Config.ENEMY_GAP;
        int bossNumber = wave / Config.BOSS_EVERY_WAVES; // 1º, 2º, 3º chefão...
        int hp = (int) ((Config.BOSS_BASE_HP + Config.BOSS_HP_PER_BOSS * (bossNumber - 1)) * difficulty.bossHpFactor);
        boss = new Boss((Config.GAME_W - w) / 2.0, -h, w, h, hp);
        GameLog.add(Thread.currentThread().getName(), "ALERTA: CHEFÃO #" + bossNumber + " chegando (vida " + hp + ")");
    }

    /**
     * Atualiza o chefão (chamado pela thread "Chefao"):
     *  1) desce até a posição (invulnerável; a tela mostra o alerta);
     *  2) depois vai de um lado a outro, descendo um pouco a cada borda;
     *  3) dispara rajadas pelos biquinhos.
     */
    synchronized void updateBoss(double dt) {
        if (boss == null || gameOver) return;
        long now = System.currentTimeMillis();

        if (boss.entering) { // fase de entrada
            boss.y += Config.BOSS_ENTER_SPEED * dt;
            if (boss.y >= Config.BOSS_TOP_Y) {
                boss.y = Config.BOSS_TOP_Y;
                boss.entering = false;
                boss.lastShot = now;
                GameLog.add(Thread.currentThread().getName(), "Chefão em posição: LUTA!");
            }
            return;
        }

        boss.x += boss.dir * Config.BOSS_SPEED * dt; // movimento lateral
        if (boss.x <= 0) {
            boss.x = 0; boss.dir = 1; bossDrop();
        } else if (boss.x + boss.w >= Config.GAME_W) {
            boss.x = Config.GAME_W - boss.w; boss.dir = -1; bossDrop();
        }

        if (boss != null && now - boss.lastShot >= difficulty.bossShootMs) { // rajada
            boss.lastShot = now;
            bossVolley();
        }
    }

    /** O chefão desce um pouco; se chegar na linha das naves, esmaga a base (elimina quem estiver vivo). */
    private void bossDrop() {
        boss.y += Config.BOSS_DROP;
        GameLog.add(Thread.currentThread().getName(), "Chefão desceu");
        if (boss.y + boss.h >= players[0].y) {
            GameLog.add(Thread.currentThread().getName(), "O chefão ESMAGOU a base!");
            for (Player p : players) {
                if (p.isAlive()) { p.lives = 1; damage(p, "chefão"); }
            }
        }
    }

    /** Dispara uma rajada: alguns biquinhos (sorteados) atiram ao mesmo tempo. */
    private void bossVolley() {
        List<Integer> beaks = new ArrayList<>();
        for (int i = 0; i < Config.BOSS_BEAKS; i++) beaks.add(i);
        java.util.Collections.shuffle(beaks, rnd);
        int shots = Math.min(difficulty.bossBeaksPerVolley, beaks.size());
        for (int k = 0; k < shots; k++) {
            int i = beaks.get(k);
            double bx = boss.x + (i + 0.5) * boss.w / Config.BOSS_BEAKS - Config.BULLET_W / 2.0;
            bullets.add(new Bullet(bx, boss.y + boss.h + Config.BOSS_BEAK_H,
                                   Config.ENEMY_BULLET_SPEED * difficulty.bulletSpeedFactor, -1, true));
        }
        GameLog.add(Thread.currentThread().getName(), "Chefão disparou " + shots + " tiros");
    }

    /** Chefão derrotado: bônus de pontos e 1 power-up especial (+3 vidas) para CADA jogador vivo. */
    private void defeatBoss(int killerId) {
        players[killerId - 1].score += Config.BOSS_KILL_SCORE;
        GameLog.add(Thread.currentThread().getName(), "CHEFÃO DERROTADO por Jogador " + killerId + "!");
        for (Player p : players) {
            if (!p.isAlive()) continue;
            double px = boss.x + boss.w * (p.id == 1 ? 0.3 : 0.7) - Config.POWERUP_SIZE / 2.0;
            powerUps.add(new PowerUp(px, boss.y + boss.h / 2.0, Config.POWERUP_BOSS_HEAL, p.id));
        }
        boss = null;
        notifyAll();
    }

    // ------------------------------------------------------------------ tiros e colisões

    /** Avança todos os tiros (de jogadores, inimigos e chefão); remove os que saíram da tela. */
    synchronized void moveBullets(double dt) {
        for (Bullet b : bullets) {
            b.y += b.vy * dt;
            if (b.y < -Config.BULLET_H || b.y > Config.GAME_H) b.alive = false;
        }
        bullets.removeIf(b -> !b.alive);
    }

    /**
     * Colisões:
     *  - tiro do jogador x inimigo: ambos somem, dono do tiro pontua, pode cair power-up;
     *  - tiro do jogador x chefão: chefão perde 1 de vida (só depois de terminar a entrada);
     *  - tiro inimigo/chefão x jogador: jogador perde 1 vida (e fica invulnerável por um tempo).
     */
    synchronized void checkCollisions() {
        long now = System.currentTimeMillis();
        for (Bullet b : bullets) {
            if (!b.alive) continue;
            if (!b.fromEnemy) {
                for (Enemy e : enemies) {
                    if (!e.alive) continue;
                    boolean hit = b.x < e.x + Config.ENEMY_W && b.x + Config.BULLET_W > e.x
                               && b.y < e.y + Config.ENEMY_H && b.y + Config.BULLET_H > e.y;
                    if (hit) {
                        b.alive = false;
                        e.alive = false;
                        players[b.owner - 1].score += 10;
                        GameLog.add(Thread.currentThread().getName(),
                                "Jogador " + b.owner + " acertou inimigo do grupo " + e.group);
                        maybeDropPowerUp(e);
                        break; // um tiro só acerta um inimigo
                    }
                }
                if (b.alive && boss != null && !boss.entering
                        && b.x < boss.x + boss.w && b.x + Config.BULLET_W > boss.x
                        && b.y < boss.y + boss.h && b.y + Config.BULLET_H > boss.y) {
                    b.alive = false;
                    boss.hp--;
                    players[b.owner - 1].score += Config.BOSS_HIT_SCORE;
                    GameLog.add(Thread.currentThread().getName(),
                            "Jogador " + b.owner + " acertou o chefão (" + Math.max(0, boss.hp) + "/" + boss.maxHp + ")");
                    if (boss.hp <= 0) defeatBoss(b.owner);
                }
            } else {
                for (Player p : players) {
                    if (!p.isAlive() || now < p.invulnerableUntil) continue; // morto/invulnerável: tiro passa
                    boolean hit = b.x < p.x + Config.PLAYER_W && b.x + Config.BULLET_W > p.x
                               && b.y < p.y + Config.PLAYER_H && b.y + Config.BULLET_H > p.y;
                    if (hit) {
                        b.alive = false;
                        damage(p, "tiro inimigo");
                        break;
                    }
                }
            }
        }
        bullets.removeIf(b -> !b.alive);
        enemies.removeIf(e -> !e.alive);
        if (waveCleared()) notifyAll(); // acorda a thread de ondas
    }

    // ------------------------------------------------------------------ power-ups

    /** Chance de o inimigo derrotado soltar um power-up (tipo sorteado). */
    private void maybeDropPowerUp(Enemy e) {
        if (rnd.nextDouble() >= Config.POWERUP_DROP_CHANCE) return;
        int type = rnd.nextBoolean() ? Config.POWERUP_RAPID : Config.POWERUP_LIFE;
        powerUps.add(new PowerUp(e.x + Config.ENEMY_W / 2.0 - Config.POWERUP_SIZE / 2.0, e.y, type));
        GameLog.add(Thread.currentThread().getName(),
                "Power-up " + (type == Config.POWERUP_RAPID ? "TIRO RAPIDO" : "+1 VIDA") + " caiu");
    }

    /** Faz os power-ups caírem e aplica o efeito quando uma nave viva (e autorizada) encosta neles. */
    synchronized void updatePowerUps(double dt) {
        for (PowerUp pu : powerUps) {
            pu.y += Config.POWERUP_SPEED * dt;
            if (pu.y > Config.GAME_H) { pu.alive = false; continue; }
            for (Player p : players) {
                if (!p.isAlive()) continue;
                if (pu.target != 0 && pu.target != p.id) continue; // especial: só o jogador-alvo pega
                boolean touch = pu.x < p.x + Config.PLAYER_W && pu.x + Config.POWERUP_SIZE > p.x
                             && pu.y < p.y + Config.PLAYER_H && pu.y + Config.POWERUP_SIZE > p.y;
                if (touch) {
                    pu.alive = false;
                    applyPowerUp(p, pu.type);
                    break;
                }
            }
        }
        powerUps.removeIf(pu -> !pu.alive);
    }

    private void applyPowerUp(Player p, int type) {
        String who = Thread.currentThread().getName();
        if (type == Config.POWERUP_RAPID) {
            p.rapidUntil = System.currentTimeMillis() + Config.RAPID_DURATION_MS;
            GameLog.add(who, "Jogador " + p.id + " pegou TIRO RAPIDO");
        } else if (type == Config.POWERUP_LIFE) {
            p.lives = Math.min(Config.MAX_LIVES, p.lives + 1);
            GameLog.add(who, "Jogador " + p.id + " pegou +1 VIDA (vidas: " + p.lives + ")");
        } else { // POWERUP_BOSS_HEAL
            p.lives = Math.min(Config.MAX_LIVES, p.lives + Config.BOSS_HEAL_AMOUNT);
            GameLog.add(who, "Jogador " + p.id + " pegou o presente do chefão (+" + Config.BOSS_HEAL_AMOUNT
                    + " vidas, total: " + p.lives + ")");
        }
    }

    // ------------------------------------------------------------------ ondas

    /**
     * Cria uma nova onda. Ondas múltiplas de BOSS_EVERY_WAVES trazem o chefão;
     * as demais: 'groups' fileiras de 'perGroup' inimigos (conforme a dificuldade).
     */
    private void spawnWave() {
        wave++;
        enemies.clear();
        if (wave % Config.BOSS_EVERY_WAVES == 0) {
            spawnBoss();
            return;
        }
        int perGroup = difficulty.perGroup;
        double startX = (Config.GAME_W - (perGroup * (Config.ENEMY_W + Config.ENEMY_GAP))) / 2.0;
        for (int g = 0; g < difficulty.groups; g++) {
            groupDir[g] = (g % 2 == 0) ? 1 : -1; // fileiras alternam o sentido inicial
            double y = 40 + g * (Config.ENEMY_H + Config.ENEMY_GAP);
            for (int i = 0; i < perGroup; i++) {
                enemies.add(new Enemy(startX + i * (Config.ENEMY_W + Config.ENEMY_GAP), y, g));
            }
        }
        GameLog.add(Thread.currentThread().getName(), "Onda " + wave + " criada");
    }

    /**
     * Dorme (wait) enquanto o jogo acabou OU a onda ainda não terminou;
     * quando a onda termina (ou o jogo é reiniciado), cria a próxima.
     */
    synchronized void waitAndSpawnWave() throws InterruptedException {
        while (running && (gameOver || !waveCleared())) wait(); // libera o lock enquanto espera
        if (running) spawnWave();
    }

    /** Encerra o jogo e acorda quem estiver em wait(). */
    synchronized void stop() {
        running = false;
        notifyAll();
    }
}

/**
 * ThreadedEngine: VERSÃO COM THREADS.
 *
 * Threads criadas:
 *   - Jogador-1, Jogador-2 : movimento + tiros de cada nave
 *   - Inimigos-Grupo-0..N  : uma thread por grupo (fileira), cada uma no seu ritmo
 *                            (anda e, às vezes, atira)
 *   - Projeteis            : move todos os tiros
 *   - Colisoes             : detecta acertos (tiros x inimigos, tiros x jogadores)
 *   - PowerUps             : faz os power-ups caírem e aplica o efeito ao pegar
 *   - Chefao               : movimento e tiros do chefão (fica ocioso fora das ondas de chefão)
 *   - Ondas                : dorme (wait) até a onda acabar e então cria outra
 *   - Render               : manda redesenhar a tela ~60x por segundo
 *
 * Como cada grupo tem sua própria thread, o custo simulado da "IA" (tecla L)
 * só atrasa o grupo afetado; o resto do jogo continua fluido.
 */
class ThreadedEngine {
    private final GameState state;
    private final List<Thread> threads = new ArrayList<>();

    ThreadedEngine(GameState state) { this.state = state; }

    /** Inicia o jogo. 'view' é o componente que será redesenhado (repaint). */
    void start(JComponent view) {
        // --- uma thread por jogador ---
        for (Player p : state.players) {
            threads.add(new Thread(() -> playerLoop(p), "Jogador-" + p.id));
        }
        // --- uma thread por grupo de inimigos ---
        for (int g = 0; g < state.difficulty.groups; g++) {
            final int group = g;
            threads.add(new Thread(() -> enemyGroupLoop(group), "Inimigos-Grupo-" + g));
        }
        // --- threads de serviço ---
        threads.add(new Thread(this::bulletLoop, "Projeteis"));
        threads.add(new Thread(this::collisionLoop, "Colisoes"));
        threads.add(new Thread(this::powerUpLoop, "PowerUps"));
        threads.add(new Thread(this::bossLoop, "Chefao"));
        threads.add(new Thread(this::waveLoop, "Ondas"));
        threads.add(new Thread(() -> renderLoop(view), "Render"));

        for (Thread t : threads) {
            t.setDaemon(true); // não impede a JVM de encerrar ao fechar a janela
            t.start();
        }
        GameLog.add("Main", "Modo COM THREADS: " + threads.size() + " threads iniciadas");
    }

    // ------------------------------------------------------------ corpos das threads

    /** Lê as teclas do jogador e atualiza nave/tiros a cada quadro. */
    private void playerLoop(Player p) {
        long last = System.nanoTime();
        try {
            while (state.running) {
                long now = System.nanoTime();
                double dt = (now - last) / 1e9; // segundos desde a iteração anterior
                last = now;
                state.updatePlayer(p, dt);
                state.tryShoot(p);
                Thread.sleep(Config.FRAME_MS);
            }
        } catch (InterruptedException e) { /* encerrando */ }
    }

    /** Cada grupo anda (e às vezes atira) no seu próprio ritmo (GROUP_DELAY_MS). */
    private void enemyGroupLoop(int g) {
        try {
            while (state.running) {
                Thread.sleep(state.groupDelay(g));          // ritmo do grupo
                int cost = Config.aiCostMs;
                if (cost > 0) Thread.sleep(cost);           // "IA lenta" simulada (FORA do lock!)
                state.moveGroup(g);
                state.enemyShoot(g);
            }
        } catch (InterruptedException e) { /* encerrando */ }
    }

    private void bulletLoop() {
        long last = System.nanoTime();
        try {
            while (state.running) {
                long now = System.nanoTime();
                state.moveBullets((now - last) / 1e9);
                last = now;
                Thread.sleep(Config.FRAME_MS);
            }
        } catch (InterruptedException e) { /* encerrando */ }
    }

    private void collisionLoop() {
        try {
            while (state.running) {
                state.checkCollisions();
                Thread.sleep(Config.FRAME_MS);
            }
        } catch (InterruptedException e) { /* encerrando */ }
    }

    private void powerUpLoop() {
        long last = System.nanoTime();
        try {
            while (state.running) {
                long now = System.nanoTime();
                state.updatePowerUps((now - last) / 1e9);
                last = now;
                Thread.sleep(Config.FRAME_MS);
            }
        } catch (InterruptedException e) { /* encerrando */ }
    }

    private void bossLoop() {
        long last = System.nanoTime();
        try {
            while (state.running) {
                long now = System.nanoTime();
                state.updateBoss((now - last) / 1e9);
                last = now;
                Thread.sleep(Config.FRAME_MS);
            }
        } catch (InterruptedException e) { /* encerrando */ }
    }

    private void waveLoop() {
        try {
            while (state.running) {
                state.waitAndSpawnWave(); // bloqueia (wait) até a onda terminar / jogo reiniciar
                Thread.sleep(500);        // pequena pausa entre ondas
            }
        } catch (InterruptedException e) { /* encerrando */ }
    }

    private void renderLoop(JComponent view) {
        try {
            while (state.running) {
                view.repaint(); // repaint() é seguro de chamar de qualquer thread
                Thread.sleep(Config.FRAME_MS);
            }
        } catch (InterruptedException e) { /* encerrando */ }
    }

    // ------------------------------------------------------------ controle

    void stop() {
        state.stop();
        for (Thread t : threads) t.interrupt();
    }

    List<Thread> getThreads() { return Collections.unmodifiableList(threads); }
}

/**
 * GamePanel: desenha o jogo (esquerda) e o painel de threads/log (direita),
 * além de tratar o teclado.
 *
 * Controles:
 *   Jogador 1: A / D (mover) e ESPAÇO (atirar)
 *   Jogador 2: SETAS ESQ/DIR (mover) e ENTER (atirar)
 *   L = liga/desliga "IA lenta" (demonstra o ganho das threads)
 *   H = mostra/esconde o painel de log
 *   R = reinicia o jogo (na tela de game over)
 *   M = volta ao menu (na tela de game over)
 *
 * Os eventos de teclado chegam na EDT (thread de eventos do Swing); aqui apenas
 * ligamos/desligamos flags volatile nos jogadores. Quem age é a thread do jogador.
 */
class GamePanel extends JPanel {
    private final GameState state;
    private final ThreadedEngine engine;
    private final String modeName;
    private Runnable onMenu; // o que fazer ao apertar M no game over (definido pelo Main)

    // contador de FPS (frames desenhados por segundo)
    private int frames = 0, fps = 0;
    private long lastFpsTime = System.currentTimeMillis();

    GamePanel(GameState state, ThreadedEngine engine, String modeName) {
        this.state = state;
        this.engine = engine;
        this.modeName = modeName;
        setPreferredSize(new Dimension(Config.GAME_W + Config.LOG_W, Config.GAME_H));
        setBackground(Color.BLACK);
        setFocusable(true);
        addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e)  { handleKey(e.getKeyCode(), true); }
            @Override public void keyReleased(KeyEvent e) { handleKey(e.getKeyCode(), false); }
        });
    }

    void setOnMenu(Runnable onMenu) { this.onMenu = onMenu; }

    /** Traduz tecla -> flag do jogador. */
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
                    Config.aiCostMs = (Config.aiCostMs == 0) ? 150 : 0;
                    GameLog.add("Teclado", "IA lenta " + (Config.aiCostMs > 0 ? "LIGADA (150 ms/passo)" : "desligada"));
                }
                break;
            case KeyEvent.VK_H:
                if (down) GameLog.visible = !GameLog.visible;
                break;
            case KeyEvent.VK_R:
                if (down) state.restartIfGameOver(); // só faz algo se o jogo acabou
                break;
            case KeyEvent.VK_M:
                if (down && onMenu != null && state.isGameOver()) onMenu.run();
                break;
            default: break;
        }
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;

        // FPS
        frames++;
        long now = System.currentTimeMillis();
        if (now - lastFpsTime >= 1000) { fps = frames; frames = 0; lastFpsTime = now; }

        drawGame(g, now);
        drawSidePanel(g);
    }

    /** Área de jogo. Segura o lock do estado para desenhar um quadro consistente. */
    private void drawGame(Graphics2D g, long now) {
        synchronized (state) {
            // inimigos: corpo + "biquinho" (canhão) embaixo, indicando que atiram
            for (Enemy e : state.enemies) {
                g.setColor(Config.GROUP_COLORS[e.group]);
                g.fillRect((int) e.x, (int) e.y, Config.ENEMY_W, Config.ENEMY_H);
                g.fillRect((int) e.x + Config.ENEMY_W / 2 - Config.ENEMY_BEAK_W / 2,
                           (int) e.y + Config.ENEMY_H, Config.ENEMY_BEAK_W, Config.ENEMY_BEAK_H);
            }
            if (state.boss != null) drawBoss(g, state.boss);
            // tiros: brancos (jogadores) e vermelhos (inimigos / chefão)
            for (Bullet b : state.bullets) {
                g.setColor(b.fromEnemy ? new Color(255, 70, 70) : Color.WHITE);
                g.fillRect((int) b.x, (int) b.y, Config.BULLET_W, Config.BULLET_H);
            }
            // power-ups
            g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 13));
            for (PowerUp pu : state.powerUps) drawPowerUp(g, pu);
            // naves (mortas não aparecem; invulneráveis piscam)
            for (Player p : state.players) {
                if (!p.isAlive()) continue;
                boolean blinkOff = now < p.invulnerableUntil && (now / 120) % 2 == 0;
                if (blinkOff) continue;
                g.setColor(p.color);
                g.fillRect((int) p.x, (int) p.y, Config.PLAYER_W, Config.PLAYER_H);
                g.fillRect((int) p.x + Config.PLAYER_W / 2 - 3, (int) p.y - 8, 6, 8); // "canhão"
            }
            drawHud(g, now);
            if (state.boss != null && state.boss.entering) drawBossAlert(g, now);
            if (state.gameOver) drawGameOver(g);
        }
        g.setColor(new Color(60, 60, 60));
        g.drawLine(Config.GAME_W, 0, Config.GAME_W, Config.GAME_H); // separador
    }

    /** Chefão: corpo grande, olhos, vários biquinhos embaixo e barra de vida dentro do corpo. */
    private void drawBoss(Graphics2D g, Boss b) {
        int bx = (int) b.x, by = (int) b.y;
        // biquinhos (canhões) embaixo
        g.setColor(new Color(200, 120, 240));
        for (int i = 0; i < Config.BOSS_BEAKS; i++) {
            int cx = bx + (int) ((i + 0.5) * b.w / Config.BOSS_BEAKS);
            g.fillRect(cx - Config.BOSS_BEAK_W / 2, by + b.h, Config.BOSS_BEAK_W, Config.BOSS_BEAK_H);
        }
        // corpo
        g.setColor(new Color(130, 50, 180));
        g.fillRect(bx, by, b.w, b.h);
        g.setColor(new Color(80, 25, 120));
        g.fillRect(bx + 10, by + 44, b.w - 20, b.h - 54);
        // olhos
        g.setColor(new Color(255, 60, 60));
        g.fillRect(bx + b.w / 4 - 12, by + 62, 24, 14);
        g.fillRect(bx + 3 * b.w / 4 - 12, by + 62, 24, 14);
        // barra de vida
        int barX = bx + 10, barY = by + 10, barW = b.w - 20, barH = 12;
        double ratio = Math.max(0, (double) b.hp / b.maxHp);
        g.setColor(new Color(60, 0, 0));
        g.fillRect(barX, barY, barW, barH);
        g.setColor(ratio > 0.5 ? new Color(80, 220, 90) : ratio > 0.25 ? new Color(255, 200, 50) : new Color(255, 70, 70));
        g.fillRect(barX, barY, (int) (barW * ratio), barH);
        g.setColor(Color.WHITE);
        g.drawRect(barX, barY, barW, barH);
        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
        g.drawString("CHEFÃO  " + Math.max(0, b.hp) + "/" + b.maxHp, barX, barY + barH + 14);
    }

    /** Desenha um power-up: amarelo "R" = tiro rápido, verde "+" = vida, rosa "+3" = presente do chefão. */
    private void drawPowerUp(Graphics2D g, PowerUp pu) {
        int size = Config.POWERUP_SIZE;
        String label;
        Color color;
        if (pu.type == Config.POWERUP_RAPID)      { color = new Color(255, 230, 60); label = "R"; }
        else if (pu.type == Config.POWERUP_LIFE)  { color = new Color(70, 230, 90);  label = "+"; }
        else                                      { color = new Color(255, 120, 190); label = "+3"; }
        g.setColor(color);
        g.fillRoundRect((int) pu.x, (int) pu.y, size, size, 6, 6);
        if (pu.target != 0) { // especial: borda na cor da nave do jogador-alvo
            g.setColor(state.players[pu.target - 1].color);
            g.setStroke(new BasicStroke(3));
            g.drawRoundRect((int) pu.x - 2, (int) pu.y - 2, size + 4, size + 4, 8, 8);
            g.setStroke(new BasicStroke(1));
        }
        g.setColor(Color.BLACK);
        g.drawString(label, (int) pu.x + (label.length() == 1 ? 5 : 1), (int) pu.y + 14);
    }

    /** Faixa piscante "ALERTA: CHEFÃO" enquanto ele desce. (Chamado dentro do lock.) */
    private void drawBossAlert(Graphics2D g, long now) {
        if ((now / 300) % 2 != 0) return; // pisca
        g.setColor(new Color(255, 0, 0, 170));
        g.fillRect(0, 290, Config.GAME_W, 80);
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 36));
        centered(g, "!! ALERTA: CHEFÃO !!", Config.GAME_W / 2, 340);
    }

    /** Placar, vidas e indicador de tiro rápido de cada jogador. (Chamado dentro do lock.) */
    private void drawHud(Graphics2D g, long now) {
        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 14));
        for (int i = 0; i < state.players.length; i++) {
            Player p = state.players[i];
            int x = 10 + i * 140;
            g.setColor(p.color);
            g.drawString("P" + p.id + ": " + p.score + (p.isAlive() ? "" : " (X)"), x, 18);
            for (int l = 0; l < p.lives; l++) g.fillRect(x + l * 14, 24, 10, 8); // 1 quadradinho por vida
            if (now < p.rapidUntil) {
                g.setColor(new Color(255, 230, 60));
                g.drawString("RAPIDO " + ((p.rapidUntil - now) / 1000 + 1) + "s", x, 48);
            }
        }
        g.setColor(Color.WHITE);
        String waveLabel = "Onda " + state.wave + (state.boss != null ? " CHEFÃO" : "");
        g.drawString(waveLabel, Config.GAME_W - g.getFontMetrics().stringWidth(waveLabel) - 10, 18);
    }

    /** Tela de fim de jogo com placar final e instruções. (Chamado dentro do lock.) */
    private void drawGameOver(Graphics2D g) {
        g.setColor(new Color(0, 0, 0, 190));
        g.fillRect(0, 0, Config.GAME_W, Config.GAME_H);

        int cx = Config.GAME_W / 2;
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 48));
        g.setColor(Color.RED);
        centered(g, "GAME OVER", cx, 240);

        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 20));
        g.setColor(state.players[0].color);
        centered(g, "P1: " + state.players[0].score + " pontos", cx, 300);
        g.setColor(state.players[1].color);
        centered(g, "P2: " + state.players[1].score + " pontos", cx, 330);
        g.setColor(Color.WHITE);
        long seconds = (state.endMs - state.startMs) / 1000;
        centered(g, "Onda alcançada: " + state.wave + "   Tempo: " + seconds + "s", cx, 370);

        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));
        g.setColor(new Color(255, 230, 60));
        centered(g, "R = reiniciar     M = menu", cx, 430);
    }

    /** Escreve um texto centralizado horizontalmente em cx. */
    private void centered(Graphics2D g, String text, int cx, int y) {
        int w = g.getFontMetrics().stringWidth(text);
        g.drawString(text, cx - w / 2, y);
    }

    /** Painel lateral: modo, FPS, lista de threads e log de eventos. */
    private void drawSidePanel(Graphics2D g) {
        int x = Config.GAME_W + 10, y = 20;
        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 13));
        g.setColor(Color.WHITE);
        g.drawString("MODO: " + modeName + "  |  " + state.difficulty.label.toUpperCase(), x, y); y += 18;
        g.drawString("FPS: " + fps + "   IA lenta: " + (Config.aiCostMs > 0 ? "SIM" : "não"), x, y); y += 18;
        g.setColor(Color.GRAY);
        g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        g.drawString("[L] IA lenta  [H] log  [R] reiniciar  [M] menu", x, y); y += 13;
        g.drawString("P1: A/D + Espaço   P2: setas + Enter", x, y); y += 20;

        // lista de threads com o estado atual (RUNNABLE, TIMED_WAITING, WAITING...)
        List<Thread> ts = engine.getThreads();
        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
        g.setColor(Color.WHITE);
        g.drawString("THREADS (" + ts.size() + "):", x, y); y += 16;
        g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        for (Thread t : ts) {
            g.setColor(colorFor(t.getName()));
            g.drawString(String.format("%-18s %s", t.getName(), t.getState()), x, y);
            y += 13;
        }

        if (!GameLog.visible) return;
        y += 10;
        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 12));
        g.setColor(Color.WHITE);
        g.drawString("LOG:", x, y); y += 16;
        g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        for (String[] line : GameLog.snapshot()) {
            g.setColor(colorFor(line[0]));
            g.drawString("[" + line[0] + "] " + line[1], x, y);
            y += 13;
        }
    }

    /** Cor estável por nome de thread, para distinguir as threads no log. */
    private Color colorFor(String name) {
        float hue = ((name.hashCode() & 0x7fffffff) % 360) / 360f;
        return Color.getHSBColor(hue, 0.55f, 1f);
    }
}
