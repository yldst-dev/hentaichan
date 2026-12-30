using System;
using System.IO;
using System.Reflection;
using System.Windows;

namespace HentaiChanInstaller
{
    public sealed class InstallerOptions
    {
        public bool IsUninstall;
        public bool IsUpdate;
        public bool IsSilent;
        public bool VerifyPayload;
        public bool RelaunchAfter;
        public int WaitPid;
        public string InstallDir;
    }

    public static class Program
    {
        [STAThread]
        public static int Main(string[] args)
        {
            InstallerOptions options = ParseArgs(args);
            string exePath = Assembly.GetExecutingAssembly().Location;

            if (options.VerifyPayload)
            {
                bool ok = InstallerEngine.VerifyEmbeddedPayload(exePath);
                return ok ? 0 : 2;
            }

            if (string.IsNullOrWhiteSpace(options.InstallDir))
            {
                options.InstallDir = InstallerEngine.ResolveDefaultInstallDir();
            }

            if (options.IsSilent)
            {
                try
                {
                    if (options.IsUninstall)
                    {
                        InstallerEngine.UninstallSync(options.InstallDir, false, null);
                    }
                    else
                    {
                        InstallerEngine.InstallSync(
                            exePath,
                            options.InstallDir,
                            true,
                            true,
                            options.WaitPid,
                            null);
                        if (options.RelaunchAfter)
                        {
                            InstallerEngine.LaunchInstalledApp(options.InstallDir);
                        }
                    }
                    return 0;
                }
                catch
                {
                    return 1;
                }
            }

            Application app = new Application();
            app.ShutdownMode = ShutdownMode.OnMainWindowClose;
            InstallerWindow window = new InstallerWindow(exePath, options);
            app.Run(window);
            return 0;
        }

        private static InstallerOptions ParseArgs(string[] args)
        {
            InstallerOptions opts = new InstallerOptions();
            if (args == null) return opts;

            for (int i = 0; i < args.Length; i++)
            {
                string arg = args[i] ?? string.Empty;
                if (arg.Equals("--uninstall", StringComparison.OrdinalIgnoreCase))
                {
                    opts.IsUninstall = true;
                }
                else if (arg.Equals("--update", StringComparison.OrdinalIgnoreCase))
                {
                    opts.IsUpdate = true;
                    opts.RelaunchAfter = true;
                }
                else if (arg.Equals("--silent", StringComparison.OrdinalIgnoreCase) ||
                         arg.Equals("/S", StringComparison.OrdinalIgnoreCase) ||
                         arg.Equals("/VERYSILENT", StringComparison.OrdinalIgnoreCase))
                {
                    opts.IsSilent = true;
                }
                else if (arg.Equals("--verify-payload", StringComparison.OrdinalIgnoreCase))
                {
                    opts.VerifyPayload = true;
                }
                else if (arg.Equals("--relaunch", StringComparison.OrdinalIgnoreCase))
                {
                    opts.RelaunchAfter = true;
                }
                else if (arg.Equals("--wait-pid", StringComparison.OrdinalIgnoreCase) && i + 1 < args.Length)
                {
                    int pid;
                    if (int.TryParse(args[++i], out pid) && pid > 0)
                    {
                        opts.WaitPid = pid;
                    }
                }
                else if (arg.Equals("--dir", StringComparison.OrdinalIgnoreCase) && i + 1 < args.Length)
                {
                    opts.InstallDir = args[++i];
                }
            }

            if (opts.IsUninstall && string.IsNullOrWhiteSpace(opts.InstallDir))
            {
                string exeDir = Path.GetDirectoryName(Assembly.GetExecutingAssembly().Location);
                if (!string.IsNullOrWhiteSpace(exeDir) && File.Exists(Path.Combine(exeDir, "HentaiChan.exe")))
                {
                    opts.InstallDir = exeDir;
                }
            }

            return opts;
        }
    }
}
