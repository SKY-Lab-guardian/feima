import java.net.URL;
import java.nio.file.*;
import java.security.MessageDigest;

/** 首次编译时准备课程所用的 JXL。也可提前手动复制到 lib 离线编译。 */
public class PrepareJxl {
    public static void main(String[] args) throws Exception {
        Path jar = Paths.get("lib", "jxl-2.6.10.jar");
        Files.createDirectories(jar.getParent());
        Path local = Paths.get("..", "资料", "参考程序", "依赖包", jar.getFileName().toString());
        Path source = Files.isRegularFile(jar) ? jar : local;
        byte[] contents;
        if (Files.isRegularFile(source)) {
            contents = Files.readAllBytes(source);
        } else {
            System.out.println("Downloading jxl-2.6.10.jar from Maven Central...");
            URL url = new URL("https://repo.maven.apache.org/maven2/net/sourceforge/jexcelapi/jxl/2.6.10/jxl-2.6.10.jar");
            try (java.io.InputStream in = url.openStream()) {
                contents = in.readAllBytes();
            }
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(contents)) hex.append(String.format("%02x", b));
        if (!hex.toString().equals("22ef54a63592876478479234e341c8ea26b4253c72465016c4689cd64cb6f17f")) {
            throw new IllegalArgumentException("Unexpected jxl-2.6.10.jar checksum");
        }
        if (!source.equals(jar)) Files.write(jar, contents);
    }
}
