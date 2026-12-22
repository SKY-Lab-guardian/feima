package fh.client.ui;

import fh.client.net.ServerClient;
import fh.common.Response;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** 一个登录会话一个串行请求队列，UI 更新只在事件线程完成。 */
public class MainFrame extends JFrame {
    static final Color INK = new Color(23, 59, 85), TEAL = new Color(0, 112, 109);
    private final ServerClient client;
    private final ExecutorService requests = Executors.newSingleThreadExecutor();
    private final JLabel status = new JLabel("正在加载…");
    private final BrowsePanel browse;
    private final AppointmentPanel appointments;
    private final JTabbedPane tabs = new JTabbedPane();
    private boolean leaving, changing;

    public MainFrame(ServerClient client, String patientId) {
        super("飞马星球医院 · 患者端");
        this.client = client;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(940, 565));
        setSize(1080, 700);
        setLocationRelativeTo(null);
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(INK);
        header.setBorder(BorderFactory.createEmptyBorder(14, 22, 14, 22));
        JLabel title = new JLabel("飞马星球医院    /    患者服务");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 20f));
        title.setForeground(Color.WHITE);
        header.add(title, BorderLayout.WEST);
        JLabel user = new JLabel("患者 ID   " + patientId + "    ");
        user.setForeground(Color.WHITE);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.setOpaque(false);
        actions.add(user);
        actions.add(button("退出登录", this::logout));
        header.add(actions, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);
        tabs.setBorder(BorderFactory.createEmptyBorder(14, 14, 10, 14));
        browse = new BrowsePanel(this);
        appointments = new AppointmentPanel(this);
        tabs.addTab("  科室·医生·排班  ", browse);
        tabs.addTab("  我的预约  ", appointments);
        tabs.addTab("  个人中心  ", new ProfilePanel(this));
        tabs.addChangeListener(e -> {
            if (tabs.getSelectedComponent() == appointments) appointments.load();
            if (tabs.getSelectedComponent() == browse) browse.refresh();
        });
        add(tabs, BorderLayout.CENTER);
        status.setBorder(BorderFactory.createEmptyBorder(0, 24, 14, 24));
        add(status, BorderLayout.SOUTH);
    }

    static JButton button(String label, Runnable action) {
        JButton button = new JButton(label);
        button.addActionListener(e -> action.run());
        return button;
    }

    static JTable table(String... headings) {
        JTable t = new JTable(new DefaultTableModel(headings, 0) {
            public boolean isCellEditable(int row, int col) { return false; }
        });
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.setFillsViewportHeight(true);
        t.setShowVerticalLines(false);
        t.setRowHeight(34);
        t.setForeground(INK);
        t.setSelectionForeground(INK);
        t.setSelectionBackground(new Color(206, 237, 233));
        t.setGridColor(new Color(222, 230, 235));
        t.setFont(t.getFont().deriveFont(14f));
        t.getTableHeader().setReorderingAllowed(false);
        t.getTableHeader().setPreferredSize(new Dimension(0, 32));
        return t;
    }

    void message(String text, boolean error) {
        status.setForeground(error ? new Color(169, 49, 39) : TEAL);
        status.setText(text);
    }

    void request(String cmd, Map<String,String> params, Consumer<Response> finish) {
        if (leaving) return;
        requests.submit(() -> {
            try {
                Response result = client.request(cmd, params);
                SwingUtilities.invokeLater(() -> {
                    if (leaving) return;
                    if (!result.isOk()) message(result.getMessage(), true);
                    finish.accept(result);
                    if (result.getCode() == 440 && !leaving) {
                        JOptionPane.showMessageDialog(this, result.getMessage());
                        backToLogin();
                    }
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    if (leaving) return;
                    leaving = true;
                    requests.shutdownNow();
                    client.close();
                    JOptionPane.showMessageDialog(this, "连接已断开。请重新启动患者端，先核对预约记录再重试。");
                    dispose();
                });
            }
        });
    }

    void change(String command, Map<String,String> fields) {
        if (changing || leaving) return;
        changing = true;
        message("正在提交，请稍候…", false);
        request(command, fields, result -> {
            changing = false;
            if (result.getCode() == 440) return;
            browse.refresh();
            appointments.load();
            if (result.isOk()) {
                String[] r = result.getRecords().get(0);
                String text = result.getMessage() + "    预约号 " + r[0] + "    该时段剩余 " + r[2] + " 个号源";
                message(text, false);
                JOptionPane.showMessageDialog(this, text, "预约记录", JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(this, result.getMessage(), "操作未完成", JOptionPane.WARNING_MESSAGE);
            }
        });
    }

    void cancelAccount() {
        if (changing) return;
        JPasswordField password = new JPasswordField(16);
        if (JOptionPane.showConfirmDialog(this, new Object[]{"请输入当前密码", password}, "注销账户",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
        if (JOptionPane.showConfirmDialog(this, "注销后将无法登录，未开始的预约将取消，历史记录保留。确认注销？",
                "确认注销", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) return;
        Map<String,String> params = new HashMap<>();
        params.put("pwd", new String(password.getPassword()));
        params.put("force", "Y");
        changing = true;
        request("CANCEL", params, r -> {
            changing = false;
            if (r.isOk()) {
                JOptionPane.showMessageDialog(this, "账户已注销");
                backToLogin();
            }
        });
    }

    private void logout() {
        if (changing || leaving) return;
        changing = true;
        request("LOGOUT", Collections.emptyMap(), r -> backToLogin());
    }

    private void backToLogin() {
        leaving = true;
        requests.shutdownNow();
        new LoginFrame(client).setVisible(true);
        dispose();
    }
}
