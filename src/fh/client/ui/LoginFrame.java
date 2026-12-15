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

    private static final Color PRIMARY = new Color(0x2E86C1);
    private static final Color SUCCESS = new Color(0x27AE60);
    private static final Color HEADER_BG = new Color(0x2874A6);
    private static final Color SUBTITLE_FG = new Color(0xD6EAF8);

    private final ServerClient client;

    public LoginFrame(ServerClient client) {
        super("飞马星球医院预约挂号微系统 - 患者端");
        this.client = client;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(520, 560);
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.add(buildHeader(), BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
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
        JPanel panel = new JPanel(new BorderLayout(0, 22));
        panel.setBorder(BorderFactory.createEmptyBorder(30, 52, 32, 52));

        JPanel form = new JPanel(new GridLayout(2, 2, 10, 18));
        form.setOpaque(false);
        JTextField idField = field();
        JPasswordField pwdField = new JPasswordField();
        styleField(pwdField);

        form.add(label("患者ID（10位数字）"));
        form.add(idField);
        form.add(label("密码"));
        form.add(pwdField);
        panel.add(form, BorderLayout.CENTER);

        JButton loginBtn = makeButton("登  录", PRIMARY);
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
            Response resp = safeRequest("LOGIN", params);
            if (resp != null && resp.isOk()) {
                enterMain(id);
            }
        });
        // 回车快捷登录
        idField.addActionListener(e -> pwdField.requestFocusInWindow());
        pwdField.addActionListener(e -> loginBtn.doClick());

        JPanel south = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        south.setOpaque(false);
        south.add(loginBtn);
        panel.add(south, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildRegisterPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 18));
        panel.setBorder(BorderFactory.createEmptyBorder(22, 52, 28, 52));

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
        form.add(label("密码（≥4位）"));
        form.add(pwdField);
        form.add(label("身份证号（18位）"));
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
            Response resp = safeRequest("REGISTER", params);
            if (resp != null && resp.isOk()) {
                JOptionPane.showMessageDialog(this, "注册成功，请登录", "提示",
                        JOptionPane.INFORMATION_MESSAGE);
                idField.setText("");
                nameField.setText("");
                pwdField.setText("");
                idCardField.setText("");
                phoneField.setText("");
            }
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
            return "密码不少于4位";
        }
        if (!Validator.checkIdCard(idCard)) {
            return "身份证号不合法";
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

    private Response safeRequest(String cmd, Map<String, String> params) {
        try {
            Response resp = client.request(cmd, params);
            if (!resp.isOk()) {
                showErr(resp.getMessage());
            }
            return resp;
        } catch (Exception e) {
            showErr("网络错误：" + e.getMessage());
            return null;
        }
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