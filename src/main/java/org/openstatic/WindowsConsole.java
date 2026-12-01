package org.openstatic;

import java.io.BufferedOutputStream;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;

/**
 * Native images write System.out/err as UTF-8, but a Windows console decodes output using its
 * code page (often 437), which garbles characters such as the block glyphs used by the startup art.
 * The JVM avoids this by encoding to the console's code page, so only native images need fixing.
 */
public final class WindowsConsole
{
    private static final int CP_UTF8 = 65001;

    private WindowsConsole()
    {
    }

    public static void useUtf8()
    {
        // Graal SDK classes are only referenced past this check, so the plain jar never loads them.
        if ("runtime".equals(System.getProperty("org.graalvm.nativeimage.imagecode")))
        {
            NativeImage.useUtf8();
        }
    }

    private static final class NativeImage
    {
        static void useUtf8()
        {
            // Folded at image build time, keeping the kernel32 calls out of non-Windows images.
            if (Platform.includedIn(Platform.WINDOWS.class))
            {
                Kernel32.useUtf8();
            }
        }
    }

    @Platforms(Platform.WINDOWS.class)
    private static final class Kernel32
    {
        @CFunction
        static native int GetConsoleOutputCP();

        @CFunction
        static native int SetConsoleOutputCP(int codePage);

        static void useUtf8()
        {
            int original = GetConsoleOutputCP();
            if (original == 0 || original == CP_UTF8 || SetConsoleOutputCP(CP_UTF8) == 0)
            {
                return;
            }
            Runtime.getRuntime().addShutdownHook(new Thread(() -> SetConsoleOutputCP(original), "console-codepage-restore"));
            if (!"UTF-8".equalsIgnoreCase(System.getProperty("stdout.encoding")))
            {
                System.setOut(utf8Stream(FileDescriptor.out));
            }
            if (!"UTF-8".equalsIgnoreCase(System.getProperty("stderr.encoding")))
            {
                System.setErr(utf8Stream(FileDescriptor.err));
            }
        }

        private static PrintStream utf8Stream(FileDescriptor fd)
        {
            return new PrintStream(new BufferedOutputStream(new FileOutputStream(fd), 128), true, StandardCharsets.UTF_8);
        }
    }
}
