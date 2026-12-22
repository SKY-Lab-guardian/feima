package fh.client.ui;

import fh.client.net.ServerClient;
import fh.common.Response;
import fh.common.Validator;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JRadioButton;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.LinkedHashMap;
import java.util.Map;

/** 登录 / 注册界面。 */
public class LoginFrame extends JFrame {

    private static final Color PRIMARY = MainFrame.TEAL;
    private static final Color SUCCESS = MainFrame.TEAL;
    private static final Color HEADER_BG = MainFrame.INK;
    private static final Color SUBTITLE_FG = new Color(0xD6EAF8);

    private final ServerClient client;
    private final JTabbedPane tabs = new JTabbedPane();
    private final JTextField loginId = field();
    private boolean busy;

    public LoginFrame(ServerClient client) {
        super("飞马星球医院预约挂号微系统 - 患者端");
        this.client = client;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(520, 560);
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.add(buildHeader(), BorderLayout.NORTH);

        tabs.setFont(font(Font.PLAIN, 14));
        tabs.setFont(font(Font.PLAIN, 13));
        tabs.addTab("登  录", buildLoginPanel());
        tabs.addTab("注  册", buildRegisterPanel());
        root.add(tabs, BorderLayout.CENTER);

        setContentPane(root);
    }

    /** 顶部品牌横幅。 */
    private JPanel buildHeader() {
        JPanel header = new JPanel();
        header.setBackground(HEADER_BG);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setBorder(BorderFactory.createEmptyBorder(22, 16, 22, 16));

        JLabel title = new JLabel("飞马星球医院", SwingConstants.CENTER);
        title.setFont(font(Font.BOLD, 26));
        title.setForeground(Color.WHITE);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel subtitle = new JLabel("预约挂号微系统 · 患者端", SwingConstants.CENTER);
        subtitle.setFont(font(Font.PLAIN, 14));
        subtitle.setForeground(SUBTITLE_FG);
        subtitle.setAlignmentX(Component.CENTER_ALIGNMENT);

        header.add(title);
        header.add(Box.createVerticalStrut(6));
        header.add(subtitle);
        return header;
    }

    private JPanel buildLoginPanel() {
        JPanel panel = new JPanel(new java.awt.GridBagLayout());
        panel.setBackground(Color.WHITE);
        JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setOpaque(false);
        JTextField idField = loginId;
        JPasswordField pwdField = new JPasswordField();
        styleField(pwdField);

        form.add(label("患者 ID（10 位数字）"));
        form.add(Box.createVerticalStrut(8));
        form.add(idField);
        form.add(Box.createVerticalStrut(20));
        form.add(label("密码"));
        form.add(Box.createVerticalStrut(8));
        form.add(pwdField);
        form.add(Box.createVerticalStrut(26));
        JButton loginBtn = makeButton("登  录", PRIMARY);
        for (Component component : new Component[]{idField, pwdField, loginBtn}) {
            ((javax.swing.JComponent) component).setAlignmentX(Component.LEFT_ALIGNMENT);
            component.setPreferredSize(new Dimension(340, 42));
            component.setMaximumSize(new Dimension(340, 42));
        }
        form.add(loginBtn);
        form.add(Box.createVerticalStrut(14));
        JLabel tip = label("首次使用请先在「注册」页创建患者账号");
        tip.setForeground(new Color(83, 104, 121));
        form.add(tip);
        panel.add(form);
        loginBtn.addActionListener(e -> {
            String id = idField.getText().trim();
            String pwd = new String(pwdField.getPassword());
            if (!Validator.checkPatientId(id)) {
                showErr("患者ID必须为10位数字");
                return;
            }
            Map<String, String> params = new LinkedHashMap<String, String>();
            params.put("id", id);
            params.put("pwd", pwd);
            submit("LOGIN", params, loginBtn, () -> enterMain(id));
        });
        // 回车快捷登录
        idField.addActionListener(e -> pwdField.requestFocusInWindow());
        pwdField.addActionListener(e -> loginBtn.doClick());

        return panel;
    }

    private JPanel buildRegisterPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 18));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createEmptyBorder(22, 42, 28, 42));

        JPanel form = new JPanel(new GridLayout(6, 2, 10, 14));
        form.setOpaque(false);
        JTextField idField = field();
        JTextField nameField = field();
        JPasswordField pwdField = new JPasswordField();
        styleField(pwdField);
        JTextField idCardField = field();
        JTextField phoneField = field();

        JRadioButton maleBtn = new JRadioButton("男（M）");
        JRadioButton femaleBtn = new JRadioButton("女（F）");
        maleBtn.setFont(font(Font.PLAIN, 14));
        femaleBtn.setFont(font(Font.PLAIN, 14));
        maleBtn.setOpaque(false);
        femaleBtn.setOpaque(false);
        ButtonGroup group = new ButtonGroup();
        group.add(maleBtn);
        group.add(femaleBtn);
        maleBtn.setSelected(true);
        JPanel genderPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        genderPanel.setOpaque(false);
        genderPanel.add(maleBtn);
        genderPanel.add(femaleBtn);

        form.add(label("患者ID（10位数字）"));
        form.add(idField);
        form.add(label("姓名（≤20字符）"));
        form.add(nameField);
        form.add(label("密码（4–128位）"));
        form.add(pwdField);
        form.add(label("身份证号（18位数字）"));
        form.add(idCardField);
        form.add(label("手机号（11位）"));
        form.add(phoneField);
        form.add(label("性别"));
        form.add(genderPanel);
        panel.add(form, BorderLayout.CENTER);

        JButton registerBtn = makeButton("注  册", SUCCESS);
        registerBtn.addActionListener(e -> {
            String id = idField.getText().trim();
            String name = nameField.getText().trim();
            String pwd = new String(pwdField.getPassword());
            String idCard = idCardField.getText().trim();
            String phone = phoneField.getText().trim();
            String gender = maleBtn.isSelected() ? "M" : "F";

            String check = validateRegister(id, name, pwd, idCard, phone, gender);
            if (check != null) {
                showErr(check);
                return;
            }

            Map<String, String> params = new LinkedHashMap<String, String>();
            params.put("id", id);
            params.put("name", name);
            params.put("pwd", pwd);
            params.put("idCard", idCard);
            params.put("phone", phone);
            params.put("gender", gender);
            submit("REGISTER", params, registerBtn, () -> {
                JOptionPane.showMessageDialog(this, "注册成功，请登录", "提示",
                        JOptionPane.INFORMATION_MESSAGE);
                idField.setText("");
                nameField.setText("");
                pwdField.setText("");
                idCardField.setText("");
                phoneField.setText("");
                loginId.setText(id);
                tabs.setSelectedIndex(0);
            });
        });
        phoneField.addActionListener(e -> registerBtn.doClick());

        JPanel south = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        south.setOpaque(false);
        south.add(registerBtn);
        panel.add(south, BorderLayout.SOUTH);
        return panel;
    }

    private String validateRegister(String id, String name, String pwd,
                                     String idCard, String phone, String gender) {
        if (!Validator.checkPatientId(id)) {
            return "患者ID必须为10位数字";
        }
        if (!Validator.checkName(name)) {
            return "姓名须为1~20个字符";
        }
        if (!Validator.checkPassword(pwd)) {
            return "密码须为 4 至 128 位，不能包含空白字符";
        }
        if (!Validator.checkIdCard(idCard)) {
            return "身份证号须为18位数字，且出生日期和校验位有效";
        }
        if (!Validator.checkAge(idCard)) {
            return "患者须年满10岁";
        }
        if (!Validator.checkPhone(phone)) {
            return "手机号格式不正确";
        }
        if (!Validator.checkGender(gender)) {
            return "性别须为M或F";
        }
        return null;
    }

    /** 网络及密码校验可能需要等待，避免阻塞 Swing 事件线程或重复提交。 */
    private void submit(String cmd, Map<String, String> params, JButton button, Runnable success) {
        if (busy) return;
        busy = true;
        String label = button.getText();
        button.setEnabled(false);
        button.setText("请稍候…");
        tabs.setEnabled(false);
        new SwingWorker<Response, Void>() {
            protected Response doInBackground() throws Exception {
                return client.request(cmd, params);
            }

            protected void done() {
                busy = false;
                button.setText(label);
                button.setEnabled(true);
                tabs.setEnabled(true);
                try {
                    Response r = get();
                    if (r.isOk()) success.run();
                    else showErr(r.getMessage());
                } catch (InterruptedException | java.util.concurrent.ExecutionException error) {
                    client.close();
                    showErr("连接中断，请重新启动患者端并核对账号状态。");
                    dispose();
                }
            }
        }.execute();
    }

    private void enterMain(String patientId) {
        MainFrame frame = new MainFrame(client, patientId);
        frame.setVisible(true);
        dispose();
    }

    private void showErr(String msg) {
        JOptionPane.showMessageDialog(this, msg, "提示", JOptionPane.ERROR_MESSAGE);
    }

    // ---- 样式辅助 ----

    private Font font(int style, int size) {
        return new Font(Font.DIALOG, style, size);
    }

    private JLabel label(String text) {
        JLabel l = new JLabel(text);
        l.setFont(font(Font.PLAIN, 14));
        return l;
    }

    private JTextField field() {
        JTextField f = new JTextField();
        styleField(f);
        return f;
    }

    private void styleField(JTextField f) {
        f.setFont(font(Font.PLAIN, 14));
        f.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(155, 175, 188)),
                BorderFactory.createEmptyBorder(2, 8, 2, 8)));
        f.setPreferredSize(new Dimension(200, 30));
    }

    private JButton makeButton(String text, Color bg) {
        JButton b = new JButton(text);
        b.setFont(font(Font.BOLD, 15));
        b.setForeground(Color.WHITE);
        b.setBackground(bg);
        b.setOpaque(true);
        b.setContentAreaFilled(true);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setBorder(BorderFactory.createEmptyBorder(10, 36, 10, 36));
        final Color normal = bg;
        b.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                b.setBackground(normal.darker());
            }

            @Override
            public void mouseExited(MouseEvent e) {
                b.setBackground(normal);
            }
        });
        return b;
    }
}