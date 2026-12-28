package fh.client;

import fh.client.net.ServerClient;
import fh.client.ui.LoginFrame;
import fh.common.Response;

import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.io.IOException;

/** 客户端入口：先连接服务端，再进入登录/注册界面。 */
public class ClientMain {

    public static void main(String[] args) {
        final String[] argv = args;
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                connectAndStart(argv);
            }
        });
    }

    private static void connectAndStart(String[] args) {
        String host = "127.0.0.1";
        int port = 9527;
        if (args.length >= 1) {
            host = args[0];
        }
        if (args.length >= 2) {
            try {
                port = Integer.parseInt(args[1]);
            } catch (NumberFormatException ignored) {
            }
        }

        // 简单连接对话框
        JTextField hostField = new JTextField(host);
        JTextField portField = new JTextField(String.valueOf(port));
        JPanel p = new JPanel(new BorderLayout(8, 8));
        JPanel grid = new JPanel(new GridLayout(2, 2, 6, 6));
        grid.add(new JLabel("服务器地址:"));
        grid.add(hostField);
        grid.add(new JLabel("端口:"));
        grid.add(portField);
        p.add(grid, BorderLayout.CENTER);

        while (true) {
            int r = JOptionPane.showConfirmDialog(null, p, "连接飞马星球医院服务端",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) {
                System.exit(0);
            }
            host = hostField.getText().trim();
            String portText = portField.getText().trim();
            try {
                port = Integer.parseInt(portText);
                if (port < 1 || port > 65535) {
                    throw new NumberFormatException();
                }
                String address = host;
                int number = port;
                new Thread(() -> connect(address, number), "patient-connect").start();
                return;
            } catch (NumberFormatException e) {
                JOptionPane.showMessageDialog(null, "端口须为 1~65535 的整数", "连接错误",
                        JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    /** 先确认长连接被接纳，再允许填写注册信息。网络等待不阻塞界面线程。 */
    private static void connect(String host, int port) {
        ServerClient client = new ServerClient(host, port);
        try {
            client.connect();
            Response ping = client.request("PING");
            if (!ping.isOk()) throw new IOException(ping.getMessage());
            SwingUtilities.invokeLater(() -> new LoginFrame(client).setVisible(true));
        } catch (IOException e) {
            client.close();
            SwingUtilities.invokeLater(() -> {
                JOptionPane.showMessageDialog(null, "连接失败：" + e.getMessage(), "连接错误", JOptionPane.ERROR_MESSAGE);
                connectAndStart(new String[]{host, String.valueOf(port)});
            });
        }
    }
}