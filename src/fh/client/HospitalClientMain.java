package fh.client;

import fh.client.net.ServerClient;
import fh.client.ui.hospital.HospitalPanel;
import fh.common.Response;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;

/** 独立医院端，和患者端使用同一 Socket 服务。 */
public final class HospitalClientMain {
    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        String port = args.length > 1 ? args[1] : "9527";
        SwingUtilities.invokeLater(() -> login(host, port));
    }

    private static void login(String address, String number) {
        JFrame frame = new JFrame("飞马星球医院 · 管理员登录");
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        JPanel form = new JPanel(new GridLayout(0, 2, 10, 12));
        form.setBorder(BorderFactory.createEmptyBorder(24, 26, 24, 26));
        JTextField host = new JTextField(address, 16), port = new JTextField(number), user = new JTextField("admin");
        JPasswordField password = new JPasswordField();
        form.add(new JLabel("服务器地址")); form.add(host);
        form.add(new JLabel("端口")); form.add(port);
        form.add(new JLabel("管理员账号")); form.add(user);
        form.add(new JLabel("登录密码")); form.add(password);
        JButton submit = new JButton("登录医院管理端");
        form.add(new JLabel("飞马星球医院")); form.add(submit);
        frame.add(form);
        submit.addActionListener(event -> {
            String server = host.getText().trim(), value = port.getText().trim();
            if (server.isEmpty() || !value.matches("[0-9]{1,5}") || Integer.parseInt(value) < 1 || Integer.parseInt(value) > 65535) {
                JOptionPane.showMessageDialog(frame, "请填写服务器地址及 1 到 65535 之间的端口");
                return;
            }
            ServerClient client = new ServerClient(server, Integer.parseInt(value));
            Map<String, String> params = new HashMap<>();
            params.put("id", user.getText().trim());
            params.put("pwd", new String(password.getPassword()));
            submit.setEnabled(false);
            new SwingWorker<Response, Void>() {
                protected Response doInBackground() throws Exception {
                    client.connect();
                    return client.request("ADMIN_LOGIN", params);
                }
                protected void done() {
                    try {
                        Response response = get();
                        if (response.isOk()) {
                            frame.dispose();
                            show(client, server, value);
                            return;
                        }
                        JOptionPane.showMessageDialog(frame, response.getMessage());
                    } catch (InterruptedException | ExecutionException e) {
                        JOptionPane.showMessageDialog(frame, "连接失败，请检查服务器地址、端口及运行状态");
                    }
                    client.close();
                    submit.setEnabled(true);
                    password.selectAll();
                }
            }.execute();
        });
        frame.getRootPane().setDefaultButton(submit);
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        password.requestFocusInWindow();
    }

    private static void show(ServerClient client, String host, String port) {
        JFrame frame = new JFrame("飞马星球医院 · 医院管理端");
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            public void windowClosed(WindowEvent event) { client.close(); }
        });
        frame.add(new HospitalPanel(client, () -> {
            frame.dispose();
            login(host, port);
        }));
        frame.setMinimumSize(new Dimension(900, 550));
        frame.setSize(1080, 700);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }
}
