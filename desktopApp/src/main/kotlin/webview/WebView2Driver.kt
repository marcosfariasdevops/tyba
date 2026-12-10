package io.gitlab.marcosfariasdev.tyba.desktop.webview

import com.sun.jna.NativeLibrary
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit

internal object WebView2Driver {
    private const val PROCESS_GRACE_MILLIS = 5_000L

    internal fun webView2BrowserArgs(proxyHost: String, proxyPort: Int): String = "--proxy-server=http://$proxyHost:$proxyPort --proxy-bypass-list=<-loopback>"

    internal fun isWindowsLoopbackAuth(uri: String?, proxyHost: String, proxyPort: Int): Boolean {
        val parsed = uri?.let { runCatching { URI(it) }.getOrNull() } ?: return false
        return parsed.host == proxyHost && (parsed.port == proxyPort || parsed.port <= 0)
    }

    fun isAvailable(): Boolean {
        if (DesktopOs.current() != DesktopOs.WINDOWS) return false
        return findWebView2Loader() != null || hasEdgeWebView2Runtime()
    }

    private fun findWebView2Loader(): String? {
        val candidates = listOf("WebView2Loader.dll", "WebView2Loader")
        return candidates.firstOrNull { name ->
            runCatching {
                NativeLibrary.getInstance(name)
                true
            }.getOrDefault(false)
        }
    }

    private fun hasEdgeWebView2Runtime(): Boolean {
        val localAppData = System.getenv("LOCALAPPDATA").orEmpty()
        val programFilesX86 = System.getenv("ProgramFiles(x86)").orEmpty()
        val roots = listOf(
            File(localAppData, "Microsoft\\EdgeWebView\\Application"),
            File(programFilesX86, "Microsoft\\EdgeWebView\\Application"),
        )
        return roots.any { dir ->
            dir.isDirectory && dir.listFiles().orEmpty().any { File(it, "msedgewebview2.exe").isFile }
        }
    }

    internal fun buildWebView2Script(command: HelperCommand): String {
        val browserArgs = webView2BrowserArgs(command.proxyHost, command.proxyPort)
        val pollScript = command.waitForSelector?.let(::selectorPollScript).orEmpty()
        val extractScript = extractPageScript(command.script)
        val hookScript = interceptHookScript()
        return """
            ${'$'}ErrorActionPreference = 'Stop'
            Add-Type -AssemblyName System.Windows.Forms
            Add-Type -AssemblyName System.Drawing
            Add-Type -AssemblyName System.Web.Extensions
            ${'$'}ser = New-Object System.Web.Script.Serialization.JavaScriptSerializer
            ${'$'}ser.MaxJsonLength = 67108864
            ${'$'}cmd = ${'$'}ser.DeserializeObject(${'$'}env:TYBA_WV_CMD)
            ${'$'}code = @'
            using System;
            using System.Collections.Generic;
            using System.Drawing;
            using System.Runtime.InteropServices;
            using System.Windows.Forms;

            public static class TybaWebView2Host {
                [DllImport("WebView2Loader.dll", CharSet = CharSet.Unicode)]
                public static extern int CreateCoreWebView2EnvironmentWithOptions(
                    string browserExecutableFolder,
                    string userDataFolder,
                    [MarshalAs(UnmanagedType.IUnknown)] object environmentOptions,
                    [MarshalAs(UnmanagedType.IUnknown)] object environmentCreatedHandler
                );

                [ComImport, Guid("B96D755E-0319-4E92-A296-23436F46A1FC"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2Environment {
                    void CreateCoreWebView2Controller(IntPtr parentWindow, [MarshalAs(UnmanagedType.IUnknown)] object handler);
                }

                [ComImport, Guid("4D00C0D1-9434-4EB6-8078-8697A560334F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2EnvironmentCompletedHandler {
                    void Invoke(int errorCode, [MarshalAs(UnmanagedType.Interface)] ICoreWebView2Environment createdEnvironment);
                }

                [ComImport, Guid("6C4819F3-C9B7-4260-8127-C9F5BDE7F68C"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2ControllerCompletedHandler {
                    void Invoke(int errorCode, [MarshalAs(UnmanagedType.Interface)] ICoreWebView2Controller createdController);
                }

                [ComImport, Guid("4D00C0D1-9434-4EB6-8078-8697A560334E"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2Controller {
                    [PreserveSig] int get_IsVisible(out bool isVisible);
                    [PreserveSig] int put_IsVisible(bool isVisible);
                    [PreserveSig] int get_Bounds(out RECT bounds);
                    [PreserveSig] int put_Bounds(RECT bounds);
                    void _p1(); void _p2(); void _p3(); void _p4();
                    void _p5(); void _p6(); void _p7(); void _p8();
                    void _p9(); void _p10(); void _p11(); void _p12();
                    void Close();
                    [PreserveSig] int get_CoreWebView2([MarshalAs(UnmanagedType.Interface)] out ICoreWebView2 coreWebView2);
                }

                [ComImport, Guid("76ECEACB-0462-4D94-AC83-423A6793775E"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2 {
                    [PreserveSig] int get_Settings([MarshalAs(UnmanagedType.IUnknown)] out object settings);
                    [PreserveSig] int get_Source([MarshalAs(UnmanagedType.LPWStr)] out string uri);
                    void Navigate([MarshalAs(UnmanagedType.LPWStr)] string uri);
                    void NavigateToString([MarshalAs(UnmanagedType.LPWStr)] string htmlContent);
                    void add_NavigationStarting([MarshalAs(UnmanagedType.IUnknown)] object eventHandler, out long token);
                    void remove_NavigationStarting(long token);
                    void _p1(); void _p2(); void _p3(); void _p4();
                    void add_NavigationCompleted([MarshalAs(UnmanagedType.IUnknown)] object eventHandler, out long token);
                    void remove_NavigationCompleted(long token);
                    void _p5(); void _p6();
                    void add_ScriptDialogOpening([MarshalAs(UnmanagedType.IUnknown)] object h, out long t);
                    void remove_ScriptDialogOpening(long t);
                    void add_PermissionRequested([MarshalAs(UnmanagedType.IUnknown)] object h, out long t);
                    void remove_PermissionRequested(long t);
                    void add_ProcessFailed([MarshalAs(UnmanagedType.IUnknown)] object h, out long t);
                    void remove_ProcessFailed(long t);
                    void AddScriptToExecuteOnDocumentCreated([MarshalAs(UnmanagedType.LPWStr)] string javaScript, [MarshalAs(UnmanagedType.IUnknown)] object handler);
                    void RemoveScriptToExecuteOnDocumentCreated([MarshalAs(UnmanagedType.LPWStr)] string id);
                    void ExecuteScript([MarshalAs(UnmanagedType.LPWStr)] string javaScript, [MarshalAs(UnmanagedType.IUnknown)] object handler);
                    void _p7(); void _p8(); void _p9();
                    [PreserveSig] int Reload();
                    void PostWebMessageAsJson([MarshalAs(UnmanagedType.LPWStr)] string webMessageAsJson);
                    void PostWebMessageAsString([MarshalAs(UnmanagedType.LPWStr)] string webMessageAsString);
                    void add_WebMessageReceived([MarshalAs(UnmanagedType.IUnknown)] object h, out long t);
                    void remove_WebMessageReceived(long t);
                    void _p10(); void _p11();
                    void add_NewWindowRequested([MarshalAs(UnmanagedType.IUnknown)] object h, out long t);
                    void remove_NewWindowRequested(long t);
                    void _p12(); void _p13();
                    void add_FrameNavigationStarting([MarshalAs(UnmanagedType.IUnknown)] object h, out long t);
                    void remove_FrameNavigationStarting(long t);
                    void AddWebResourceRequestedFilter([MarshalAs(UnmanagedType.LPWStr)] string uri, int resourceContext);
                    void RemoveWebResourceRequestedFilter([MarshalAs(UnmanagedType.LPWStr)] string uri, int resourceContext);
                    void add_WebResourceRequested([MarshalAs(UnmanagedType.IUnknown)] object h, out long t);
                    void remove_WebResourceRequested(long t);
                }

                [ComImport, Guid("9AC06880-042D-4C2B-8D97-7EA0C4D1B868"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2_10 : ICoreWebView2 {
                    void add_BasicAuthenticationRequested([MarshalAs(UnmanagedType.IUnknown)] object h, out long t);
                }

                [ComImport, Guid("5B495469-E119-438A-9B18-7604F25F2E49"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2NavigationStartingEventArgs {
                    [PreserveSig] int get_Uri([MarshalAs(UnmanagedType.LPWStr)] out string uri);
                    [PreserveSig] int get_IsUserInitiated(out bool isUserInitiated);
                    [PreserveSig] int get_IsRedirected(out bool isRedirected);
                    [PreserveSig] int get_RequestHeaders([MarshalAs(UnmanagedType.IUnknown)] out object headers);
                    [PreserveSig] int get_Cancel(out bool cancel);
                    [PreserveSig] int put_Cancel(bool cancel);
                }

                [ComImport, Guid("34ACB11C-FC37-4418-9132-F9C21D1EAFB9"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2NewWindowRequestedEventArgs {
                    [PreserveSig] int get_Uri([MarshalAs(UnmanagedType.LPWStr)] out string uri);
                    [PreserveSig] int put_NewWindow([MarshalAs(UnmanagedType.IUnknown)] object newWindow);
                    [PreserveSig] int get_NewWindow([MarshalAs(UnmanagedType.IUnknown)] out object newWindow);
                    [PreserveSig] int put_Handled(bool handled);
                }

                [ComImport, Guid("9AC06880-042D-4C2B-8D97-7EA0C4D1B869"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2BasicAuthenticationRequestedEventArgs {
                    [PreserveSig] int get_Uri([MarshalAs(UnmanagedType.LPWStr)] out string uri);
                    [PreserveSig] int get_Challenge([MarshalAs(UnmanagedType.LPWStr)] out string challenge);
                    [PreserveSig] int get_Response([MarshalAs(UnmanagedType.Interface)] out ICoreWebView2BasicAuthenticationResponse response);
                    [PreserveSig] int get_Cancel(out bool cancel);
                    [PreserveSig] int put_Cancel(bool cancel);
                }

                [ComImport, Guid("07023F7D-2D77-4D67-9040-6E7D428C6A40"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2BasicAuthenticationResponse {
                    [PreserveSig] int get_UserName([MarshalAs(UnmanagedType.LPWStr)] out string userName);
                    [PreserveSig] int put_UserName([MarshalAs(UnmanagedType.LPWStr)] string userName);
                    [PreserveSig] int get_Password([MarshalAs(UnmanagedType.LPWStr)] out string password);
                    [PreserveSig] int put_Password([MarshalAs(UnmanagedType.LPWStr)] string password);
                }

                [ComImport, Guid("9A2BE885-7F0B-4B26-B6DD-C969BAA00BF1"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2NavigationStartingEventHandler {
                    void Invoke([MarshalAs(UnmanagedType.Interface)] ICoreWebView2 sender, [MarshalAs(UnmanagedType.Interface)] ICoreWebView2NavigationStartingEventArgs args);
                }

                [ComImport, Guid("D33A35BF-1C49-4F98-93AB-006E0533FE1C"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2NavigationCompletedEventHandler {
                    void Invoke([MarshalAs(UnmanagedType.Interface)] ICoreWebView2 sender, [MarshalAs(UnmanagedType.IUnknown)] object args);
                }

                [ComImport, Guid("D4C185FE-C81C-4989-97AF-2D3FA7AB5651"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2NewWindowRequestedEventHandler {
                    void Invoke([MarshalAs(UnmanagedType.Interface)] ICoreWebView2 sender, [MarshalAs(UnmanagedType.Interface)] ICoreWebView2NewWindowRequestedEventArgs args);
                }

                [ComImport, Guid("58B4D6C2-18D4-497E-B39B-9A96533FA278"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2BasicAuthenticationRequestedEventHandler {
                    void Invoke([MarshalAs(UnmanagedType.Interface)] ICoreWebView2 sender, [MarshalAs(UnmanagedType.Interface)] ICoreWebView2BasicAuthenticationRequestedEventArgs args);
                }

                [ComImport, Guid("49511172-CC67-4BCA-9923-137112F4C4CC"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2ExecuteScriptCompletedHandler {
                    void Invoke(int errorCode, [MarshalAs(UnmanagedType.LPWStr)] string resultObjectAsJson);
                }

                [StructLayout(LayoutKind.Sequential)]
                public struct RECT { public int left, top, right, bottom; }

                public sealed class Runner : ICoreWebView2EnvironmentCompletedHandler, ICoreWebView2ControllerCompletedHandler,
                    ICoreWebView2NavigationStartingEventHandler, ICoreWebView2NavigationCompletedEventHandler,
                    ICoreWebView2NewWindowRequestedEventHandler, ICoreWebView2BasicAuthenticationRequestedEventHandler,
                    ICoreWebView2ExecuteScriptCompletedHandler {
                    private readonly Form _form;
                    private readonly string _url;
                    private readonly string _proxyHost;
                    private readonly int _proxyPort;
                    private readonly string _proxyUser;
                    private readonly string _proxyPass;
                    private readonly string[] _domains;
                    private readonly string[] _exact;
                    private readonly bool _headless;
                    private readonly string _pollScript;
                    private readonly string _extractScript;
                    private readonly string _hookScript;
                    private ICoreWebView2Controller _ctrl;
                    private ICoreWebView2 _wv;
                    private int _evalStage = 0;
                    public bool Ok = false;
                    public bool Cancelled = false;
                    public string Error = null;
                    public string ResultJson = null;

                    public Runner(Form form, string url, string proxyHost, int proxyPort, string proxyUser, string proxyPass, string[] domains, string[] exact, bool headless, string pollScript, string extractScript, string hookScript) {
                        _form = form; _url = url; _proxyHost = proxyHost; _proxyPort = proxyPort;
                        _proxyUser = proxyUser; _proxyPass = proxyPass; _domains = domains; _exact = exact;
                        _headless = headless; _pollScript = pollScript; _extractScript = extractScript; _hookScript = hookScript;
                    }

                    private bool IsUrlAllowed(string raw) {
                        Uri u;
                        if (!Uri.TryCreate(raw, UriKind.Absolute, out u)) return false;
                        if (u.Scheme != "http" && u.Scheme != "https") return false;
                        if (!string.IsNullOrEmpty(u.UserInfo)) return false;
                        var h = u.Host.ToLowerInvariant().Trim('[', ']').TrimEnd('.');
                        foreach (var e in _exact) if (h == e) return true;
                        foreach (var d in _domains) if (h == d || h.EndsWith("." + d)) return true;
                        return false;
                    }

                    public void Start(string storageDir) {
                        int hr = CreateCoreWebView2EnvironmentWithOptions(null, storageDir, null, this);
                        if (hr < 0) { Error = "WebView2 CreateEnvironment failed: 0x" + hr.ToString("X8"); _form.Close(); }
                    }

                    public void Invoke(int errorCode, ICoreWebView2Environment env) {
                        if (errorCode != 0 || env == null) { Error = "WebView2 environment error: 0x" + errorCode.ToString("X8"); _form.Close(); return; }
                        env.CreateCoreWebView2Controller(_form.Handle, this);
                    }

                    public void Invoke(int errorCode, ICoreWebView2Controller ctrl) {
                        if (errorCode != 0 || ctrl == null) { Error = "WebView2 controller error: 0x" + errorCode.ToString("X8"); _form.Close(); return; }
                        _ctrl = ctrl;
                        _ctrl.get_CoreWebView2(out _wv);
                        var b = new RECT { left = 0, top = _headless ? 0 : 40, right = _form.ClientSize.Width, bottom = _form.ClientSize.Height };
                        _ctrl.put_Bounds(b);
                        _ctrl.put_IsVisible(true);
                        _form.Resize += (s, e) => { _ctrl.put_Bounds(new RECT { left = 0, top = _headless ? 0 : 40, right = _form.ClientSize.Width, bottom = _form.ClientSize.Height }); };
                        long t;
                        _wv.add_NavigationStarting(this, out t);
                        _wv.add_NavigationCompleted(this, out t);
                        _wv.add_NewWindowRequested(this, out t);
                        var wv10 = _wv as ICoreWebView2_10;
                        if (wv10 != null) wv10.add_BasicAuthenticationRequested(this, out t);
                        _wv.AddScriptToExecuteOnDocumentCreated(_hookScript, null);
                        _wv.Navigate(_url);
                    }

                    public void Invoke(ICoreWebView2 sender, ICoreWebView2NavigationStartingEventArgs args) {
                        string uri; args.get_Uri(out uri);
                        if (uri != "about:blank" && !IsUrlAllowed(uri)) args.put_Cancel(true);
                    }

                    public void Invoke(ICoreWebView2 sender, ICoreWebView2NewWindowRequestedEventArgs args) {
                        args.put_Handled(true);
                    }

                    public void Invoke(ICoreWebView2 sender, ICoreWebView2BasicAuthenticationRequestedEventArgs args) {
                        string uri; args.get_Uri(out uri);
                        Uri u;
                        if (Uri.TryCreate(uri, UriKind.Absolute, out u) && u.Host == _proxyHost && (u.Port == _proxyPort || u.Port <= 0)) {
                            ICoreWebView2BasicAuthenticationResponse resp;
                            args.get_Response(out resp);
                            resp.put_UserName(_proxyUser);
                            resp.put_Password(_proxyPass);
                        } else {
                            args.put_Cancel(true);
                        }
                    }

                    public void Invoke(ICoreWebView2 sender, object args) {
                        if (!_headless) return;
                        if (!string.IsNullOrEmpty(_pollScript)) {
                            _evalStage = 1;
                            _wv.ExecuteScript(_pollScript, this);
                        } else {
                            _evalStage = 2;
                            _wv.ExecuteScript(_extractScript, this);
                        }
                    }

                    public void Invoke(int errorCode, string resultJson) {
                        if (_evalStage == 1) {
                            if (resultJson == "true") {
                                _evalStage = 2;
                                _wv.ExecuteScript(_extractScript, this);
                            } else {
                                var t = new System.Windows.Forms.Timer { Interval = 150 };
                                t.Tick += (s, e) => { t.Stop(); t.Dispose(); _wv.ExecuteScript(_pollScript, this); };
                                t.Start();
                            }
                            return;
                        }
                        if (_evalStage == 2) {
                            Ok = true;
                            ResultJson = resultJson;
                            _form.Close();
                        }
                    }

                    public void FinishInteractive() {
                        Cancelled = false;
                        Ok = true;
                        _evalStage = 2;
                        _wv.ExecuteScript(_extractScript, this);
                    }
                }
            }
            '@
            Add-Type -TypeDefinition ${'$'}code -ReferencedAssemblies System.Windows.Forms,System.Drawing
            ${'$'}env:WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS = ${helperJson.encodeToString(browserArgs)}
            ${'$'}form = New-Object System.Windows.Forms.Form
            ${'$'}form.Text = [string]${'$'}cmd['title']
            ${'$'}form.Size = New-Object System.Drawing.Size(1024, 720)
            ${'$'}headless = ([string]${'$'}cmd['mode'] -eq 'headless')
            if (${'$'}headless) {
                ${'$'}form.ShowInTaskbar = ${'$'}false
                ${'$'}form.WindowState = [System.Windows.Forms.FormWindowState]::Minimized
                ${'$'}form.Opacity = 0
            }
            ${'$'}domains = @(${'$'}cmd['domains'] | ForEach-Object { [string]${'$'}_ })
            ${'$'}exact = @(${'$'}cmd['exactHosts'] | ForEach-Object { [string]${'$'}_ })
            ${'$'}runner = New-Object TybaWebView2Host+Runner(
                ${'$'}form, [string]${'$'}cmd['url'], [string]${'$'}cmd['proxyHost'], [int]${'$'}cmd['proxyPort'],
                [string]${'$'}cmd['proxyUser'], [string]${'$'}cmd['proxyPassword'], ${'$'}domains, ${'$'}exact,
                ${'$'}headless, ${helperJson.encodeToString(pollScript)}, ${helperJson.encodeToString(extractScript)}, ${helperJson.encodeToString(hookScript)}
            )
            if (-not ${'$'}headless) {
                ${'$'}done = New-Object System.Windows.Forms.Button
                ${'$'}done.Text = 'Done'
                ${'$'}done.Dock = [System.Windows.Forms.DockStyle]::Top
                ${'$'}done.Height = 36
                ${'$'}done.Add_Click({ ${'$'}runner.FinishInteractive() })
                ${'$'}form.Controls.Add(${'$'}done)
                ${'$'}form.Add_FormClosing({ if (-not ${'$'}runner.Ok) { ${'$'}runner.Cancelled = ${'$'}true } })
            }
            ${'$'}form.Add_Shown({ ${'$'}runner.Start([string]${'$'}cmd['storageDir']) })
            [System.Windows.Forms.Application]::Run(${'$'}form)
            if (${'$'}runner.Cancelled) {
                Write-Output (${'$'}ser.Serialize(@{ ok = ${'$'}true; cancelled = ${'$'}true }))
            } elseif (${'$'}runner.Ok -and ${'$'}runner.ResultJson) {
                ${'$'}payload = ${'$'}ser.DeserializeObject(${'$'}ser.DeserializeObject(${'$'}runner.ResultJson))
                Write-Output (${'$'}ser.Serialize(@{ ok = ${'$'}true; url = ${'$'}payload['url']; html = ${'$'}payload['html']; scriptResult = ${'$'}payload['scriptResult']; userAgent = ${'$'}payload['userAgent']; pageCookie = ${'$'}payload['pageCookie']; intercepted = @(${'$'}payload['intercepted']) }))
            } else {
                Write-Output (${'$'}ser.Serialize(@{ ok = ${'$'}false; error = (${'$'}runner.Error ?? 'WebView2 exited without a result') }))
            }
        """.trimIndent()
    }

    fun run(command: HelperCommand): HelperResult {
        if (DesktopOs.current() != DesktopOs.WINDOWS) {
            return HelperResult(ok = false, error = "WebView2Driver runs on Windows only")
        }
        if (!isAvailable()) {
            return HelperResult(ok = false, error = "Microsoft Edge WebView2 Runtime is not installed on this Windows system")
        }
        File(command.storageDir).mkdirs()
        val script = buildWebView2Script(command)
        val process = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-STA", "-Command", "-")
            .apply { environment()["TYBA_WV_CMD"] = helperJson.encodeToString(HelperCommand.serializer(), command) }
            .redirectErrorStream(false)
            .start()
        return try {
            process.outputStream.bufferedWriter().use { it.write(script) }
            val timeout = command.timeoutMillis?.plus(PROCESS_GRACE_MILLIS)
            if (timeout != null) {
                if (!process.waitFor(timeout, TimeUnit.MILLISECONDS)) {
                    process.destroyForcibly()
                    return HelperResult(ok = false, error = "WebView2 timed out after ${command.timeoutMillis}ms")
                }
            } else {
                process.waitFor()
            }
            val stdout = process.inputStream.bufferedReader().readText().trim()
            val stderr = process.errorStream.bufferedReader().readText().trim()
            if (stdout.isEmpty()) {
                HelperResult(ok = false, error = stderr.ifEmpty { "WebView2 exited with code ${process.exitValue()}" })
            } else {
                helperJson.decodeFromString(HelperResult.serializer(), stdout)
            }
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }
}
