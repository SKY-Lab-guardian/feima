package fh.client.ui;

import fh.client.net.ServerClient;
import fh.common.Protocol;
import fh.common.Response;
import fh.common.Validator;

import javax.swing.BorderFactory;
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
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.LinkedHashMap;
import java.util.Map;

/** 登录 / 注册界面。 */
public class LoginFrame extends JFrame {

    private final ServerClient client;

    public LoginFrame(ServerClient client) {
        super("飞马星球医院预约挂号微系统 - 患者端");
        this.client = client;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(480, 420);
        setLocationRelativeTo(null);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("登录", buildLoginPanel());
        tabs.addTab("注册", buildRegisterPanel());
        setContentPane(tabs);
    }

    private JPanel buildLoginPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JPanel form = new JPanel(new GridLayout(2, 2, 8, 8));
        JTextField idField = new JTextField();
        JPasswordField pwdField = new JPasswordField();
        form.add(new JLabel("患者ID (10位数字):"));
        form.add(idField);
        form.add(new JLabel("密码:"));
        form.add(pwdField);

        JButton loginBtn = new JButton("登 录");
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

        JPanel south = new JPanel(new FlowLayout(FlowLayout.CENTER));
        south.add(loginBtn);

        panel.add(form, BorderLayout.CENTER);
        panel.add(south, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildRegisterPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(12, 16, 16, 16));

        JPanel form = new JPanel(new GridLayout(6, 2, 8, 8));
        JTextField idField = new JTextField();
        JTextField nameField = new JTextField();
        JPasswordField pwdField = new JPasswordField();
        JTextField idCardField = new JTextField();
        JTextField phoneField = new JTextField();
        JRadioButton maleBtn = new JRadioButton("男(M)");
        JRadioButton femaleBtn = new JRadioButton("女(F)");
        ButtonGroup group = new ButtonGroup();
        group.add(maleBtn);
        group.add(femaleBtn);
        maleBtn.setSelected(true);
        JPanel genderPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        genderPanel.add(maleBtn);
        genderPanel.add(femaleBtn);

        form.add(new JLabel("患者ID (10位数字):"));
        form.add(idField);
        form.add(new JLabel("姓名 (≤20字符):"));
        form.add(nameField);
        form.add(new JLabel("密码 (≥4位):"));
        form.add(pwdField);
        form.add(new JLabel("身份证号 (18位):"));
        form.add(idCardField);
        form.add(new JLabel("手机号 (11位):"));
        form.add(phoneField);
        form.add(new JLabel("性别:"));
        form.add(genderPanel);

        JButton registerBtn = new JButton("注 册");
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

        JPanel south = new JPanel(new FlowLayout(FlowLayout.CENTER));
        south.add(registerBtn);

        panel.add(form, BorderLayout.CENTER);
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
}