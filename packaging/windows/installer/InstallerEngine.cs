using Microsoft.Win32;
using System;
using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Reflection;
using System.Text;
using System.Threading;

namespace HentaiChanInstaller
{
    public static class InstallerEngine
    {
        private const string TrailerMagic = "HCSETUP1";
        private const int TrailerSize = 24;
        private const string UninstallRegistryPath = @"Software\Microsoft\Windows\CurrentVersion\Uninstall\HentaiChan";
        private const string AppExeName = "HentaiChan.exe";
        private const string UninstallExeName = "Uninstall.exe";

        public static string GetInstallerVersion()
        {
            Version v = Assembly.GetExecutingAssembly().GetName().Version;
            if (v == null) return "1.7.0";
            return string.Format("{0}.{1}.{2}", v.Major, v.Minor, v.Build);
        }

        public static string ResolveDefaultInstallDir()
        {
            try
            {
                using (RegistryKey key = Registry.CurrentUser.OpenSubKey(UninstallRegistryPath))
                {
                    if (key != null)
                    {
                        string existing = key.GetValue("InstallLocation") as string;
                        if (!string.IsNullOrWhiteSpace(existing))
                        {
                            return existing.Trim();
                        }
                    }
                }
            }
            catch
            {
            }

            string localAppData = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
            if (string.IsNullOrWhiteSpace(localAppData))
            {
                localAppData = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
            }
            return Path.Combine(localAppData, "HentaiChan");
        }

        public static bool IsWindowsLightTheme()
        {
            try
            {
                using (RegistryKey key = Registry.CurrentUser.OpenSubKey(@"Software\Microsoft\Windows\CurrentVersion\Themes\Personalize"))
                {
                    if (key != null)
                    {
                        object val = key.GetValue("AppsUseLightTheme");
                        if (val is int)
                        {
                            return ((int)val) != 0;
                        }
                    }
                }
            }
            catch
            {
            }
            return false;
        }

        public static bool TryReadPayloadTrailer(string exePath, out long payloadOffset, out long payloadLength)
        {
            payloadOffset = 0;
            payloadLength = 0;
            if (string.IsNullOrWhiteSpace(exePath) || !File.Exists(exePath)) return false;

            try
            {
                using (FileStream fs = new FileStream(exePath, FileMode.Open, FileAccess.Read, FileShare.Read))
                {
                    if (fs.Length < TrailerSize + 64) return false;
                    fs.Seek(-TrailerSize, SeekOrigin.End);
                    byte[] trailer = new byte[TrailerSize];
                    int read = fs.Read(trailer, 0, TrailerSize);
                    if (read != TrailerSize) return false;

                    string magic = Encoding.ASCII.GetString(trailer, 0, 8);
                    if (!string.Equals(magic, TrailerMagic, StringComparison.Ordinal)) return false;

                    long offset = BitConverter.ToInt64(trailer, 8);
                    long length = BitConverter.ToInt64(trailer, 16);
                    if (offset <= 0 || length <= 0 || offset + length + TrailerSize != fs.Length) return false;

                    payloadOffset = offset;
                    payloadLength = length;
                    return true;
                }
            }
            catch
            {
                return false;
            }
        }

        public static bool VerifyEmbeddedPayload(string exePath)
        {
            long offset;
            long length;
            if (!TryReadPayloadTrailer(exePath, out offset, out length)) return false;

            try
            {
                using (FileStream fs = new FileStream(exePath, FileMode.Open, FileAccess.Read, FileShare.Read))
                using (BoundedReadStream slice = new BoundedReadStream(fs, offset, length))
                using (ZipArchive archive = new ZipArchive(slice, ZipArchiveMode.Read, true))
                {
                    bool foundMainExe = false;
                    foreach (ZipArchiveEntry entry in archive.Entries)
                    {
                        string normalized = entry.FullName.Replace('\\', '/');
                        if (normalized.Equals(AppExeName, StringComparison.OrdinalIgnoreCase))
                        {
                            foundMainExe = true;
                            break;
                        }
                    }
                    return foundMainExe && archive.Entries.Count > 5;
                }
            }
            catch
            {
                return false;
            }
        }

        public static void InstallSync(
            string setupExePath,
            string installDir,
            bool createDesktopShortcut,
            bool createStartMenuShortcut,
            int waitPid,
            Action<double, string> onProgress)
        {
            if (string.IsNullOrWhiteSpace(installDir))
            {
                throw new InvalidOperationException("설치 경로가 올바르지 않습니다.");
            }

            string targetRoot = Path.GetFullPath(installDir.Trim());
            string targetRootWithSep = targetRoot.EndsWith(Path.DirectorySeparatorChar.ToString(), StringComparison.Ordinal)
                ? targetRoot
                : targetRoot + Path.DirectorySeparatorChar;

            long payloadOffset;
            long payloadLength;
            if (!TryReadPayloadTrailer(setupExePath, out payloadOffset, out payloadLength))
            {
                throw new InvalidOperationException("설치 패키지가 손상되었거나 앱 데이터가 포함되어 있지 않습니다.");
            }

            Report(onProgress, 0.04, "실행 중인 HentaiChan 종료를 확인하는 중...");
            WaitForProcessExit(waitPid, 15000);
            StopRunningAppInDirectory(targetRoot);

            Directory.CreateDirectory(targetRoot);

            Report(onProgress, 0.08, "이전 앱 파일 정리 중...");
            DeleteSubdirectoryIfExists(Path.Combine(targetRoot, "app"));
            DeleteSubdirectoryIfExists(Path.Combine(targetRoot, "runtime"));

            long totalUncompressed = 0;
            using (FileStream fs = new FileStream(setupExePath, FileMode.Open, FileAccess.Read, FileShare.Read))
            using (BoundedReadStream slice = new BoundedReadStream(fs, payloadOffset, payloadLength))
            using (ZipArchive archive = new ZipArchive(slice, ZipArchiveMode.Read, true))
            {
                long totalBytes = 0;
                foreach (ZipArchiveEntry entry in archive.Entries)
                {
                    if (!string.IsNullOrEmpty(entry.Name))
                    {
                        totalBytes += Math.Max(1L, entry.Length);
                    }
                }
                if (totalBytes <= 0) totalBytes = 1;

                long extractedBytes = 0;
                int lastPercent = -1;
                byte[] buffer = new byte[64 * 1024];

                foreach (ZipArchiveEntry entry in archive.Entries)
                {
                    string cleanRelative = entry.FullName.Replace('/', Path.DirectorySeparatorChar).TrimStart(Path.DirectorySeparatorChar);
                    if (string.IsNullOrWhiteSpace(cleanRelative)) continue;

                    string fullDestination = Path.GetFullPath(Path.Combine(targetRoot, cleanRelative));
                    if (!fullDestination.StartsWith(targetRootWithSep, StringComparison.OrdinalIgnoreCase))
                    {
                        throw new InvalidOperationException("유효하지 않은 패키지 경로가 감지되어 설치를 중단했습니다.");
                    }

                    if (string.IsNullOrEmpty(entry.Name))
                    {
                        Directory.CreateDirectory(fullDestination);
                        continue;
                    }

                    string parent = Path.GetDirectoryName(fullDestination);
                    if (!string.IsNullOrEmpty(parent))
                    {
                        Directory.CreateDirectory(parent);
                    }

                    using (Stream entryStream = entry.Open())
                    using (FileStream outStream = new FileStream(fullDestination, FileMode.Create, FileAccess.Write, FileShare.None))
                    {
                        int bytesRead;
                        while ((bytesRead = entryStream.Read(buffer, 0, buffer.Length)) > 0)
                        {
                            outStream.Write(buffer, 0, bytesRead);
                            extractedBytes += bytesRead;
                            totalUncompressed += bytesRead;
                        }
                    }

                    double ratio = Math.Min(1.0, (double)extractedBytes / (double)totalBytes);
                    int percent = (int)Math.Round(ratio * 100.0);
                    if (percent != lastPercent)
                    {
                        lastPercent = percent;
                        Report(onProgress, 0.10 + ratio * 0.78, string.Format("앱 파일 설치 중... ({0}%)", percent));
                    }
                }
            }

            Report(onProgress, 0.90, "제거 프로그램 복사 중...");
            string uninstallExePath = Path.Combine(targetRoot, UninstallExeName);
            WriteInstallerStub(setupExePath, payloadOffset, uninstallExePath);

            string appExePath = Path.Combine(targetRoot, AppExeName);
            Report(onProgress, 0.94, "바로가기 및 앱 정보 등록 중...");
            if (createStartMenuShortcut)
            {
                string startPrograms = Environment.GetFolderPath(Environment.SpecialFolder.Programs);
                string startDir = Path.Combine(startPrograms, "HentaiChan");
                Directory.CreateDirectory(startDir);
                CreateShortcut(Path.Combine(startDir, "HentaiChan.lnk"), appExePath, targetRoot, "HentaiChan 만화 뷰어");
            }
            if (createDesktopShortcut)
            {
                string desktop = Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory);
                CreateShortcut(Path.Combine(desktop, "HentaiChan.lnk"), appExePath, targetRoot, "HentaiChan 만화 뷰어");
            }

            RegisterUninstallEntry(targetRoot, appExePath, uninstallExePath, totalUncompressed);
            Report(onProgress, 1.0, "설치가 완료되었습니다.");
        }

        public static void UninstallSync(
            string installDir,
            bool removeUserData,
            Action<double, string> onProgress)
        {
            string targetRoot = Path.GetFullPath(installDir.Trim());
            Report(onProgress, 0.12, "실행 중인 HentaiChan 종료 중...");
            StopRunningAppInDirectory(targetRoot);

            Report(onProgress, 0.30, "바로가기 및 레지스트리 정리 중...");
            TryDeleteFile(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory), "HentaiChan.lnk"));
            DeleteSubdirectoryIfExists(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs), "HentaiChan"));
            try
            {
                Registry.CurrentUser.DeleteSubKeyTree(UninstallRegistryPath, false);
            }
            catch
            {
            }

            Report(onProgress, 0.55, "앱 파일 삭제 중...");
            DeleteSubdirectoryIfExists(Path.Combine(targetRoot, "app"));
            DeleteSubdirectoryIfExists(Path.Combine(targetRoot, "runtime"));
            TryDeleteFile(Path.Combine(targetRoot, AppExeName));
            TryDeleteFile(Path.Combine(targetRoot, "HentaiChan.ico"));

            if (removeUserData)
            {
                Report(onProgress, 0.80, "사용자 기록 및 캐시 삭제 중...");
                string roaming = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "HentaiChan");
                string localCache = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "HentaiChan", "Cache");
                DeleteSubdirectoryIfExists(roaming);
                DeleteSubdirectoryIfExists(localCache);
            }

            Report(onProgress, 0.95, "마무리 정리 중...");
            ScheduleSelfCleanup(targetRoot);
            Report(onProgress, 1.0, "제거가 완료되었습니다.");
        }

        public static void LaunchInstalledApp(string installDir)
        {
            string exe = Path.Combine(installDir, AppExeName);
            if (!File.Exists(exe)) return;
            try
            {
                ProcessStartInfo psi = new ProcessStartInfo
                {
                    FileName = exe,
                    WorkingDirectory = installDir,
                    UseShellExecute = true
                };
                Process.Start(psi);
            }
            catch
            {
            }
        }

        private static void WriteInstallerStub(string sourceExe, long stubLength, string destinationPath)
        {
            using (FileStream input = new FileStream(sourceExe, FileMode.Open, FileAccess.Read, FileShare.Read))
            using (FileStream output = new FileStream(destinationPath, FileMode.Create, FileAccess.Write, FileShare.None))
            {
                byte[] buffer = new byte[64 * 1024];
                long remaining = stubLength;
                while (remaining > 0)
                {
                    int toRead = (int)Math.Min(buffer.Length, remaining);
                    int read = input.Read(buffer, 0, toRead);
                    if (read <= 0) break;
                    output.Write(buffer, 0, read);
                    remaining -= read;
                }
            }
        }

        private static void RegisterUninstallEntry(string installDir, string appExePath, string uninstallExePath, long sizeBytes)
        {
            using (RegistryKey key = Registry.CurrentUser.CreateSubKey(UninstallRegistryPath))
            {
                if (key == null) return;
                key.SetValue("DisplayName", "HentaiChan", RegistryValueKind.String);
                key.SetValue("DisplayVersion", GetInstallerVersion(), RegistryValueKind.String);
                key.SetValue("Publisher", "HentaiChan", RegistryValueKind.String);
                key.SetValue("InstallLocation", installDir, RegistryValueKind.String);
                key.SetValue("DisplayIcon", appExePath, RegistryValueKind.String);
                key.SetValue("UninstallString", string.Format("\"{0}\" --uninstall --dir \"{1}\"", uninstallExePath, installDir), RegistryValueKind.String);
                key.SetValue("QuietUninstallString", string.Format("\"{0}\" --uninstall --silent --dir \"{1}\"", uninstallExePath, installDir), RegistryValueKind.String);
                key.SetValue("EstimatedSize", (int)Math.Max(1L, sizeBytes / 1024L), RegistryValueKind.DWord);
                key.SetValue("NoModify", 1, RegistryValueKind.DWord);
                key.SetValue("NoRepair", 1, RegistryValueKind.DWord);
            }
        }

        private static void CreateShortcut(string shortcutPath, string targetPath, string workingDir, string description)
        {
            try
            {
                Type shellType = Type.GetTypeFromProgID("WScript.Shell");
                if (shellType == null) return;
                object shell = Activator.CreateInstance(shellType);
                object shortcut = shellType.InvokeMember("CreateShortcut", BindingFlags.InvokeMethod, null, shell, new object[] { shortcutPath });
                Type shortcutType = shortcut.GetType();
                shortcutType.InvokeMember("TargetPath", BindingFlags.SetProperty, null, shortcut, new object[] { targetPath });
                shortcutType.InvokeMember("WorkingDirectory", BindingFlags.SetProperty, null, shortcut, new object[] { workingDir });
                shortcutType.InvokeMember("Description", BindingFlags.SetProperty, null, shortcut, new object[] { description });
                shortcutType.InvokeMember("IconLocation", BindingFlags.SetProperty, null, shortcut, new object[] { targetPath + ",0" });
                shortcutType.InvokeMember("Save", BindingFlags.InvokeMethod, null, shortcut, null);
            }
            catch
            {
            }
        }

        private static void WaitForProcessExit(int pid, int timeoutMs)
        {
            if (pid <= 0) return;
            try
            {
                using (Process p = Process.GetProcessById(pid))
                {
                    if (!p.HasExited)
                    {
                        p.WaitForExit(timeoutMs);
                    }
                }
            }
            catch
            {
            }
        }

        private static void StopRunningAppInDirectory(string targetRoot)
        {
            string expectedExe = Path.Combine(targetRoot, AppExeName);
            try
            {
                Process[] procs = Process.GetProcessesByName("HentaiChan");
                foreach (Process p in procs)
                {
                    try
                    {
                        string path = null;
                        try { path = p.MainModule != null ? p.MainModule.FileName : null; } catch { }
                        if (path == null || string.Equals(path, expectedExe, StringComparison.OrdinalIgnoreCase))
                        {
                            p.CloseMainWindow();
                            if (!p.WaitForExit(3500))
                            {
                                p.Kill();
                                p.WaitForExit(4000);
                            }
                        }
                    }
                    catch
                    {
                    }
                    finally
                    {
                        p.Dispose();
                    }
                }
                Thread.Sleep(250);
            }
            catch
            {
            }
        }

        private static void ScheduleSelfCleanup(string installDir)
        {
            try
            {
                string uninstallExe = Path.Combine(installDir, UninstallExeName);
                if (!File.Exists(uninstallExe)) return;
                string root = Path.GetPathRoot(installDir);
                if (string.Equals(installDir.TrimEnd('\\'), (root ?? string.Empty).TrimEnd('\\'), StringComparison.OrdinalIgnoreCase))
                {
                    return;
                }
                ProcessStartInfo psi = new ProcessStartInfo
                {
                    FileName = "cmd.exe",
                    Arguments = string.Format("/c ping 127.0.0.1 -n 3 > nul & del /f /q \"{0}\" & rd \"{1}\" 2>nul", uninstallExe, installDir),
                    WindowStyle = ProcessWindowStyle.Hidden,
                    CreateNoWindow = true,
                    UseShellExecute = false
                };
                Process.Start(psi);
            }
            catch
            {
            }
        }

        private static void DeleteSubdirectoryIfExists(string path)
        {
            if (string.IsNullOrWhiteSpace(path) || !Directory.Exists(path)) return;
            for (int attempt = 0; attempt < 4; attempt++)
            {
                try
                {
                    Directory.Delete(path, true);
                    return;
                }
                catch
                {
                    Thread.Sleep(250);
                }
            }
        }

        private static void TryDeleteFile(string path)
        {
            if (string.IsNullOrWhiteSpace(path) || !File.Exists(path)) return;
            try
            {
                File.Delete(path);
            }
            catch
            {
            }
        }

        private static void Report(Action<double, string> onProgress, double value, string message)
        {
            if (onProgress != null)
            {
                onProgress(value, message);
            }
        }

        private sealed class BoundedReadStream : Stream
        {
            private readonly Stream _inner;
            private readonly long _start;
            private readonly long _length;
            private long _position;

            public BoundedReadStream(Stream inner, long start, long length)
            {
                _inner = inner;
                _start = start;
                _length = length;
                _position = 0;
                _inner.Seek(_start, SeekOrigin.Begin);
            }

            public override bool CanRead { get { return true; } }
            public override bool CanSeek { get { return true; } }
            public override bool CanWrite { get { return false; } }
            public override long Length { get { return _length; } }

            public override long Position
            {
                get { return _position; }
                set { Seek(value, SeekOrigin.Begin); }
            }

            public override int Read(byte[] buffer, int offset, int count)
            {
                long remaining = _length - _position;
                if (remaining <= 0) return 0;
                int toRead = (int)Math.Min(count, remaining);
                _inner.Seek(_start + _position, SeekOrigin.Begin);
                int read = _inner.Read(buffer, offset, toRead);
                _position += read;
                return read;
            }

            public override long Seek(long offset, SeekOrigin origin)
            {
                long next;
                if (origin == SeekOrigin.Begin) next = offset;
                else if (origin == SeekOrigin.Current) next = _position + offset;
                else next = _length + offset;
                if (next < 0) next = 0;
                if (next > _length) next = _length;
                _position = next;
                _inner.Seek(_start + _position, SeekOrigin.Begin);
                return _position;
            }

            public override void Flush() { }
            public override void SetLength(long value) { throw new NotSupportedException(); }
            public override void Write(byte[] buffer, int offset, int count) { throw new NotSupportedException(); }
        }
    }
}
