package fh.client.ui;

import fh.client.net.ServerClient;
import fh.common.Protocol;
import fh.common.Response;

import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.LinkedHashMap;
import java.util.Map;

/** 患者端主界面：个人中心 / 科室医生排班 / 我的预约。 */
public class MainFrame extends JFrame {

    protected final ServerClient client;
    protected final String patientId;

    public MainFrame(ServerClient client, String patientId) {
        super("飞马星球医院预约挂号微系统 - 患者端");
        this.client = client;
        this.patientId = patientId;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(860, 620);
        setLocationRelativeTo(null);

        setLayout(new BorderLayout());
        add(buildHeader(), BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("个人中心", new ProfilePanel(this));
        tabs.addTab("科室·医生·排班", new BrowsePanel(this));
        tabs.addTab("我的预约", new AppointmentPanel(this));
        add(tabs, BorderLayout.CENTER);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        JLabel title = new JLabel("  当前患者ID: " + patientId);
        header.add(title, BorderLayout.WEST);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        javax.swing.JButton cancelBtn = new javax.swing.JButton("注销账户");
        cancelBtn.addActionListener(e -> doCancel());
        javax.swing.JButton logoutBtn = new javax.swing.JButton("退出登录");
        logoutBtn.addActionListener(e -> doLogout());
        actions.add(cancelBtn);
        actions.add(logoutBtn);
        header.add(actions, BorderLayout.EAST);
        return header;
    }

    protected void doCancel() {
        // 注销：需密码 + 确认
        JPanel p = new JPanel(new GridLayout(1, 2, 6, 6));
        p.add(new JLabel("请输入密码:"));
        JPasswordFieldAdapter pwd = new JPasswordFieldAdapter();
        p.add(pwd.field());
        int r = JOptionPane.showConfirmDialog(this, p, "注销账户",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (r != JOptionPane.OK_OPTION) {
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(this,
                "注销后账户将被删除，未完成预约将被取消，是否继续？", "确认注销",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        Map<String, String> params = new LinkedHashMap<String, String>();
        params.put("pwd", pwd.text());
        params.put("force", "Y");
        Response resp = request("CANCEL", params);
        if (resp != null && resp.isOk()) {
            JOptionPane.showMessageDialog(this, "账户已注销", "提示",
                    JOptionPane.INFORMATION_MESSAGE);
            backToLogin();
        }
    }

    protected void doLogout() {
        request("LOGOUT");
        backToLogin();
    }

    protected void backToLogin() {
        LoginFrame login = new LoginFrame(client);
        login.setVisible(true);
        dispose();
    }

    protected Response request(String cmd) {
        return request(cmd, new LinkedHashMap<String, String>());
    }

    protected Response request(String cmd, Map<String, String> params) {
        try {
            Response resp = client.request(cmd, params);
            if (!resp.isOk()) {
                JOptionPane.showMessageDialog(this, resp.getMessage(), "提示",
                        JOptionPane.ERROR_MESSAGE);
            }
            return resp;
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "网络错误：" + e.getMessage(), "错误",
                    JOptionPane.ERROR_MESSAGE);
            return null;
        }
    }

    /** 供子面板使用的字段封装，避免在多个类中重复引入 JPasswordField。 */
    static class JPasswordFieldAdapter {
        private final javax.swing.JPasswordField field = new javax.swing.JPasswordField();

        javax.swing.JPasswordField field() {
            return field;
        }

        String text() {
            return new String(field.getPassword());
        }
    }
}