using System.Diagnostics;
using System.Reflection;
using System.Windows.Forms;

namespace CrityGuard;

internal static class Program
{
    private const string ScriptResource = "CrityGuard.Embedded.CrityGuard.ps1";

    [STAThread]
    private static int Main(string[] args)
    {
        bool selfTest = args.Length > 0 && string.Equals(
            args[0], "--self-test", StringComparison.OrdinalIgnoreCase);
        WriteSelfTestDiagnostic("Launcher started. Args: " + string.Join(" | ", args));
        string? temporaryDirectory = null;

        try
        {
            string windowsDirectory = Environment.GetFolderPath(Environment.SpecialFolder.Windows);
            string powershellPath = Path.Combine(
                windowsDirectory, "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
            if (!File.Exists(powershellPath))
            {
                return Fail("Windows PowerShell 5.1 was not found. Crity Guard requires the Windows component included with Windows 10/11.", selfTest);
            }

            temporaryDirectory = Path.Combine(
                Path.GetTempPath(), "CrityGuard-" + Guid.NewGuid().ToString("N"));
            Directory.CreateDirectory(temporaryDirectory);
            string scriptPath = Path.Combine(temporaryDirectory, "CrityGuard.ps1");

            using (Stream? embeddedScript = Assembly.GetExecutingAssembly()
                       .GetManifestResourceStream(ScriptResource))
            {
                if (embeddedScript is null)
                {
                    return Fail("The embedded Crity Guard scanner was not found. Reinstall the app from its official release.", selfTest);
                }
                using FileStream destination = File.Create(scriptPath);
                embeddedScript.CopyTo(destination);
            }

            var startInfo = new ProcessStartInfo
            {
                FileName = powershellPath,
                UseShellExecute = false,
                CreateNoWindow = true,
                WindowStyle = ProcessWindowStyle.Hidden,
                RedirectStandardOutput = true,
                RedirectStandardError = true
            };
            startInfo.ArgumentList.Add("-NoLogo");
            startInfo.ArgumentList.Add("-NoProfile");
            startInfo.ArgumentList.Add("-NonInteractive");
            startInfo.ArgumentList.Add("-STA");
            startInfo.ArgumentList.Add("-WindowStyle");
            startInfo.ArgumentList.Add("Hidden");
            // This is process-scoped only; the machine's execution policy is not changed.
            startInfo.ArgumentList.Add("-ExecutionPolicy");
            startInfo.ArgumentList.Add("Bypass");
            startInfo.ArgumentList.Add("-File");
            startInfo.ArgumentList.Add(scriptPath);
            if (selfTest)
            {
                startInfo.ArgumentList.Add("-SelfTestOnly");
            }

            using Process scanner = Process.Start(startInfo)
                ?? throw new InvalidOperationException("Windows PowerShell could not be started.");
            Task<string> standardOutput = scanner.StandardOutput.ReadToEndAsync();
            Task<string> standardError = scanner.StandardError.ReadToEndAsync();
            scanner.WaitForExit();
            Task.WaitAll(standardOutput, standardError);

            if (selfTest)
            {
                // The PowerShell self-test exits with code zero only after the scanner
                // verifies its in-memory EICAR sample. Do not depend on redirected text
                // encoding or Windows PowerShell's formatting in this GUI-subsystem process.
                bool passed = scanner.ExitCode == 0;
                WriteSelfTestDiagnostic(
                    "PowerShell exit code: " + scanner.ExitCode
                    + "\nSTDOUT:\n" + standardOutput.Result
                    + "\nSTDERR:\n" + standardError.Result);
                return passed ? 0 : 1;
            }

            if (scanner.ExitCode != 0)
            {
                string details = standardError.Result.Trim();
                if (string.IsNullOrWhiteSpace(details))
                {
                    details = standardOutput.Result.Trim();
                }
                return Fail(string.IsNullOrWhiteSpace(details)
                    ? "Crity Guard could not start. Try again or check that Windows PowerShell is available."
                    : "Crity Guard could not start:\n\n" + Limit(details, 1200), false);
            }

            return 0;
        }
        catch (Exception exception)
        {
            return Fail("Crity Guard could not start:\n\n" + Limit(exception.Message, 1200), selfTest);
        }
        finally
        {
            if (temporaryDirectory is not null)
            {
                try
                {
                    if (Directory.Exists(temporaryDirectory))
                    {
                        Directory.Delete(temporaryDirectory, recursive: true);
                    }
                }
                catch
                {
                    // The temporary script contains only Crity's own scanner source.
                }
            }
        }
    }

    private static int Fail(string message, bool selfTest)
    {
        if (selfTest)
        {
            WriteSelfTestDiagnostic(message);
        }
        else
        {
            MessageBox.Show(
                message,
                "Crity Guard",
                MessageBoxButtons.OK,
                MessageBoxIcon.Error);
        }
        return 1;
    }

    private static void WriteSelfTestDiagnostic(string message)
    {
        string? logPath = Environment.GetEnvironmentVariable("CRITY_SELF_TEST_LOG");
        if (string.IsNullOrWhiteSpace(logPath))
        {
            return;
        }
        try
        {
            File.AppendAllText(logPath, message + Environment.NewLine);
        }
        catch
        {
            // The workflow can still report the process exit code if writing the log fails.
        }
    }

    private static string Limit(string text, int maxLength)
    {
        return text.Length <= maxLength ? text : text[..maxLength] + "…";
    }
}
