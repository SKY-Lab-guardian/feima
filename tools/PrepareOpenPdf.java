import java.net.URL;
import java.nio.file.*;
import java.security.MessageDigest;

/** 首次编译时准备生成月度 PDF 所需的 OpenPDF（1.3.x 为最后兼容 Java 8 的分支）。也可提前手动复制到 lib 离线编译。 */
public class PrepareOpenPdf {
    public static void main(String[] args) throws Exception {
        Path jar = Paths.get("lib", "openpdf-1.3.45.jar");
        Files.createDirectories(jar.getParent());
        Path local = Paths.get("..", "资料", "参考程序", "依赖包", jar.getFileName().toString());
        Path source = Files.isRegularFile(jar) ? jar : local;
        byte[] contents;
        if (Files.isRegularFile(source)) {
            contents = Files.readAllBytes(source);
        } else {
            System.out.println("Downloading openpdf-1.3.45.jar from Maven Central...");
            URL url = new URL("https://repo.maven.apache.org/maven2/com/github/librepdf/openpdf/1.3.45/openpdf-1.3.45.jar");
            try (java.io.InputStream in = url.openStream()) {
                contents = in.readAllBytes();
            }
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(contents)) hex.append(String.format("%02x", b));
        if (!hex.toString().equals("28e7ee4e951c64826a9bd1b6670502b67c182d90e128785fe7c5172eabb49566")) {
            throw new IllegalArgumentException("Unexpected openpdf-1.3.45.jar checksum");
        }
        if (!source.equals(jar)) Files.write(jar, contents);
    }
}
