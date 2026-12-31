package io.gitlab.marcosfariasdev.tyba.desktop.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WEBVIEW_SCRIPT_PENDING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.mergeInterceptedRequests
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewScriptStateKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.URI

internal const val WEBVIEW2_WORKER_CACHE = "TYBA_WV_WORKER_CACHE"
internal const val WEBVIEW2_LOADER = "tyba.webview2"

internal object WebView2Driver {
    private const val PROCESS_GRACE_MILLIS = 5_000L

    // why: WebRTC sends UDP past the proxy, which shows the person's address. Runtime 158 reads only the second name; the first is the older one
    private const val WEBRTC_THROUGH_PROXY = "--force-webrtc-ip-handling-policy=disable_non_proxied_udp --webrtc-ip-handling-policy=disable_non_proxied_udp"

    internal fun webView2BrowserArgs(proxyHost: String, proxyPort: Int): String = "--proxy-server=http://$proxyHost:$proxyPort --proxy-bypass-list=<-loopback> $WEBRTC_THROUGH_PROXY"

    internal fun isWindowsLoopbackAuth(uri: String?, proxyHost: String, proxyPort: Int): Boolean {
        val parsed = uri?.let { runCatching { URI(it) }.getOrNull() } ?: return false
        return parsed.host == proxyHost && (parsed.port == proxyPort || parsed.port <= 0)
    }

    /** What this system lacks to run the driver, or null when nothing. */
    fun missing(): String? = missing(loader = webView2Loader() != null, runtime = hasEdgeWebView2Runtime())

    internal fun missing(loader: Boolean, runtime: Boolean): String? = when {
        !loader -> "WebView2Loader.dll is missing: -D$WEBVIEW2_LOADER names its full path"
        !runtime -> "the Microsoft Edge WebView2 Runtime is not installed"
        else -> null
    }

    /** The `WebView2Loader.dll` of the package, which the launcher names (`app/desktopApp/build.gradle.kts`). */
    private fun webView2Loader(): File? = System.getProperty(WEBVIEW2_LOADER)?.let(::File)?.takeIf { it.isAbsolute && it.isFile }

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

    @Serializable
    internal data class RequestData(
        val command: HelperCommand,
        val loader: String,
        val browserArgs: String,
        val pollScript: String,
        val extractScript: String,
        val hookScript: String,
        val initScript: String,
    )

    internal fun requestData(command: HelperCommand, loader: String): RequestData = RequestData(
        command,
        loader,
        webView2BrowserArgs(command.proxyHost, command.proxyPort),
        command.waitForSelector?.let(::selectorPollScript).orEmpty(),
        extractPageScript(command.script, webViewScriptStateKey()),
        interceptHookScript(command),
        initScriptOf(command).orEmpty(),
    )

    internal fun buildWebView2Script(): String {
        val pendingLiteral = csharpStringLiteral(helperJson.encodeToString(WEBVIEW_SCRIPT_PENDING))
        return """
            ${'$'}ErrorActionPreference = 'Stop'
            Add-Type -AssemblyName System.Windows.Forms
            Add-Type -AssemblyName System.Drawing
            Add-Type -AssemblyName System.Web.Extensions
            ${'$'}ser = New-Object System.Web.Script.Serialization.JavaScriptSerializer
            ${'$'}ser.MaxJsonLength = 67108864
            [Console]::InputEncoding = New-Object System.Text.UTF8Encoding(${'$'}false)
            [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding(${'$'}false)
            ${'$'}request = ${'$'}ser.DeserializeObject([Console]::ReadLine())
            ${'$'}cmd = ${'$'}request['command']
            ${'$'}headers = @()
            if (${'$'}cmd['headers'] -is [System.Collections.IDictionary]) {
                foreach (${'$'}k in ${'$'}cmd['headers'].Keys) {
                    ${'$'}headers += ([string]${'$'}k + ': ' + [string]${'$'}cmd['headers'][${'$'}k])
                }
            }
            ${'$'}sep = [string][char]13 + [string][char]10
            ${'$'}headerText = (${'$'}headers -join ${'$'}sep)
            ${'$'}code = @'
            using System;
            using System.Collections.Generic;
            using System.Diagnostics;
            using System.Runtime.InteropServices;
            using System.Text.RegularExpressions;
            using System.Windows.Forms;

            public static class TybaWebView2Host {
                [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
                private static extern IntPtr LoadLibraryW(string path);

                // The loader comes from the package by its full path; DllImport then finds the module already loaded under this name.
                [DllImport("WebView2Loader.dll", CharSet = CharSet.Unicode)]
                public static extern int CreateCoreWebView2EnvironmentWithOptions(
                    string browserExecutableFolder,
                    string userDataFolder,
                    [MarshalAs(UnmanagedType.Interface)] ICoreWebView2EnvironmentOptions environmentOptions,
                    [MarshalAs(UnmanagedType.Interface)] ICoreWebView2EnvironmentCompletedHandler environmentCreatedHandler
                );

                [ComImport, Guid("2fde08a8-1e9a-4766-8c05-95a9ceb9d1c5"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2EnvironmentOptions {
                    void get_AdditionalBrowserArguments([MarshalAs(UnmanagedType.LPWStr)] out string value);
                    void put_AdditionalBrowserArguments([MarshalAs(UnmanagedType.LPWStr)] string value);
                    void get_Language([MarshalAs(UnmanagedType.LPWStr)] out string value);
                    void put_Language([MarshalAs(UnmanagedType.LPWStr)] string value);
                    void get_TargetCompatibleBrowserVersion([MarshalAs(UnmanagedType.LPWStr)] out string value);
                    void put_TargetCompatibleBrowserVersion([MarshalAs(UnmanagedType.LPWStr)] string value);
                    void get_AllowSingleSignOnUsingOSPrimaryAccount([MarshalAs(UnmanagedType.Bool)] out bool allow);
                    void put_AllowSingleSignOnUsingOSPrimaryAccount([MarshalAs(UnmanagedType.Bool)] bool allow);
                }

                // The proxy goes in here: an elevated process gets no arguments from WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS and
                // would open the page past the proxy.
                public sealed class Options : ICoreWebView2EnvironmentOptions {
                    // The first runtime with ICoreWebView2_10, which signs in to the proxy.
                    private const string OLDEST_RUNTIME = "100.0.1185.36";
                    private readonly string _arguments;
                    public Options(string arguments) { _arguments = arguments; }
                    public void get_AdditionalBrowserArguments(out string value) { value = _arguments; }
                    public void put_AdditionalBrowserArguments(string value) { }
                    public void get_Language(out string value) { value = null; }
                    public void put_Language(string value) { }
                    public void get_TargetCompatibleBrowserVersion(out string value) { value = OLDEST_RUNTIME; }
                    public void put_TargetCompatibleBrowserVersion(string value) { }
                    public void get_AllowSingleSignOnUsingOSPrimaryAccount(out bool allow) { allow = false; }
                    public void put_AllowSingleSignOnUsingOSPrimaryAccount(bool allow) { }
                }

                [ComImport, Guid("4e8a3389-c9d8-4bd2-b6b5-124fee6cc14d"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2EnvironmentCompletedHandler {
                    void Invoke(int errorCode, [MarshalAs(UnmanagedType.Interface)] ICoreWebView2Environment createdEnvironment);
                }

                [ComImport, Guid("6c4819f3-c9b7-4260-8127-c9f5bde7f68c"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2ControllerCompletedHandler {
                    void Invoke(int errorCode, [MarshalAs(UnmanagedType.Interface)] ICoreWebView2Controller createdController);
                }

                [ComImport, Guid("b96d755e-0319-4e92-a296-23436f46a1fc"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2Environment {
                    void CreateCoreWebView2Controller(IntPtr parentWindow, [MarshalAs(UnmanagedType.Interface)] ICoreWebView2ControllerCompletedHandler handler);
                    void _env1(); void _env2(); void _env3(); void _env4();
                }

                // A ComImport interface does not carry its base interface's methods into its own table, so each later version
                // reserves the slots of all the versions before it and is reached with a cast.
                [ComImport, Guid("41f3632b-5ef4-404f-ad82-2d606c5a9a21"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2Environment2 {
                    void _base1(); void _base2(); void _base3(); void _base4(); void _base5();
                    [PreserveSig]
                    int CreateWebResourceRequest(
                        [MarshalAs(UnmanagedType.LPWStr)] string uri,
                        [MarshalAs(UnmanagedType.LPWStr)] string method,
                        IntPtr postData,
                        [MarshalAs(UnmanagedType.LPWStr)] string headers,
                        [MarshalAs(UnmanagedType.Interface)] out ICoreWebView2WebResourceRequest request);
                }

                [ComImport, Guid("97055cd4-512c-4264-8b5f-e3f446cea6a5"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2WebResourceRequest {
                    [PreserveSig] int get_Uri([MarshalAs(UnmanagedType.LPWStr)] out string uri);
                    [PreserveSig] int put_Uri([MarshalAs(UnmanagedType.LPWStr)] string uri);
                    [PreserveSig] int get_Method([MarshalAs(UnmanagedType.LPWStr)] out string method);
                    [PreserveSig] int put_Method([MarshalAs(UnmanagedType.LPWStr)] string method);
                    [PreserveSig] int get_Content([MarshalAs(UnmanagedType.IUnknown)] out object content);
                    [PreserveSig] int put_Content([MarshalAs(UnmanagedType.IUnknown)] object content);
                    [PreserveSig] int get_Headers([MarshalAs(UnmanagedType.Interface)] out ICoreWebView2HttpRequestHeaders headers);
                }

                [ComImport, Guid("e86cac0e-5523-465c-b536-8fb9fc8c8c60"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2HttpRequestHeaders {
                    void _h1(); void _h2(); void _h3();
                    [PreserveSig] int SetHeader([MarshalAs(UnmanagedType.LPWStr)] string name, [MarshalAs(UnmanagedType.LPWStr)] string value);
                    void _h5();
                    [PreserveSig] int get_Iterator([MarshalAs(UnmanagedType.Interface)] out ICoreWebView2HttpHeadersCollectionIterator iterator);
                }

                [ComImport, Guid("0702fc30-f43b-47bb-ab52-a42cb552ad9f"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2HttpHeadersCollectionIterator {
                    [PreserveSig] int GetCurrentHeader([MarshalAs(UnmanagedType.LPWStr)] out string name, [MarshalAs(UnmanagedType.LPWStr)] out string value);
                    [PreserveSig] int get_HasCurrentHeader([MarshalAs(UnmanagedType.Bool)] out bool hasCurrent);
                    [PreserveSig] int MoveNext([MarshalAs(UnmanagedType.Bool)] out bool hasNext);
                }

                [ComImport, Guid("453e667f-12c7-49d4-be6d-ddbe7956f57a"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2WebResourceRequestedEventArgs {
                    [PreserveSig] int get_Request([MarshalAs(UnmanagedType.Interface)] out ICoreWebView2WebResourceRequest request);
                    void _a1(); void _a2(); void _a3(); void _a4();
                }

                [ComImport, Guid("ab00b74c-15f1-4646-80e8-e76341d25d71"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2WebResourceRequestedEventHandler {
                    void Invoke([MarshalAs(UnmanagedType.Interface)] ICoreWebView2 sender, [MarshalAs(UnmanagedType.Interface)] ICoreWebView2WebResourceRequestedEventArgs args);
                }

                [ComImport, Guid("4d00c0d1-9434-4eb6-8078-8697a560334f"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2Controller {
                    [PreserveSig] int get_IsVisible([MarshalAs(UnmanagedType.Bool)] out bool isVisible);
                    [PreserveSig] int put_IsVisible([MarshalAs(UnmanagedType.Bool)] bool isVisible);
                    [PreserveSig] int get_Bounds(out RECT bounds);
                    [PreserveSig] int put_Bounds(RECT bounds);
                    void _c1(); void _c2(); void _c3(); void _c4(); void _c5(); void _c6(); void _c7(); void _c8();
                    void _c9(); void _c10(); void _c11(); void _c12(); void _c13(); void _c14(); void _c15(); void _c16(); void _c17();
                    void Close();
                    [PreserveSig] int get_CoreWebView2([MarshalAs(UnmanagedType.Interface)] out ICoreWebView2 coreWebView2);
                }

                [ComImport, Guid("76eceacb-0462-4d94-ac83-423a6793775e"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2 {
                    [PreserveSig] int get_Settings([MarshalAs(UnmanagedType.IUnknown)] out object settings);
                    [PreserveSig] int get_Source([MarshalAs(UnmanagedType.LPWStr)] out string uri);
                    void Navigate([MarshalAs(UnmanagedType.LPWStr)] string uri);
                    void NavigateToString([MarshalAs(UnmanagedType.LPWStr)] string htmlContent);
                    void add_NavigationStarting([MarshalAs(UnmanagedType.Interface)] ICoreWebView2NavigationStartingEventHandler eventHandler, out long token);
                    void remove_NavigationStarting(long token);
                    void _w1(); void _w2(); void _w3(); void _w4(); void _w5(); void _w6();
                    void add_NavigationCompleted([MarshalAs(UnmanagedType.Interface)] ICoreWebView2NavigationCompletedEventHandler eventHandler, out long token);
                    void remove_NavigationCompleted(long token);
                    void _w7(); void _w8(); void _w9(); void _w10(); void _w11(); void _w12(); void _w13(); void _w14(); void _w15(); void _w16();
                    void AddScriptToExecuteOnDocumentCreated([MarshalAs(UnmanagedType.LPWStr)] string javaScript, [MarshalAs(UnmanagedType.IUnknown)] object handler);
                    void RemoveScriptToExecuteOnDocumentCreated([MarshalAs(UnmanagedType.LPWStr)] string id);
                    void ExecuteScript([MarshalAs(UnmanagedType.LPWStr)] string javaScript, [MarshalAs(UnmanagedType.Interface)] ICoreWebView2ExecuteScriptCompletedHandler handler);
                    void _w17();
                    [PreserveSig] int Reload();
                    void PostWebMessageAsJson([MarshalAs(UnmanagedType.LPWStr)] string webMessageAsJson);
                    void PostWebMessageAsString([MarshalAs(UnmanagedType.LPWStr)] string webMessageAsString);
                    void _w18(); void _w19();
                    void _w20(); void _w21(); void _w22(); void _w23(); void _w24(); void _w25(); void _w26(); void _w27();
                    void add_NewWindowRequested([MarshalAs(UnmanagedType.Interface)] ICoreWebView2NewWindowRequestedEventHandler eventHandler, out long token);
                    void remove_NewWindowRequested(long token);
                    void _w28(); void _w29(); void _w30(); void _w31(); void _w32(); void _w33(); void _w34(); void _w35(); void _w36();
                    void add_WebResourceRequested([MarshalAs(UnmanagedType.Interface)] ICoreWebView2WebResourceRequestedEventHandler eventHandler, out long token);
                    void remove_WebResourceRequested(long token);
                    [PreserveSig] int AddWebResourceRequestedFilter([MarshalAs(UnmanagedType.LPWStr)] string uri, int resourceContext);
                    [PreserveSig] int RemoveWebResourceRequestedFilter([MarshalAs(UnmanagedType.LPWStr)] string uri, int resourceContext);
                    void _w41(); void _w42();
                }

                [ComImport, Guid("9e8f0cf8-e670-4b5e-b2bc-73e061e3184c"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2_2 {
                    void _base1(); void _base2(); void _base3(); void _base4(); void _base5(); void _base6(); void _base7(); void _base8();
                    void _base9(); void _base10(); void _base11(); void _base12(); void _base13(); void _base14(); void _base15(); void _base16();
                    void _base17(); void _base18(); void _base19(); void _base20(); void _base21(); void _base22(); void _base23(); void _base24();
                    void _base25(); void _base26(); void _base27(); void _base28(); void _base29(); void _base30(); void _base31(); void _base32();
                    void _base33(); void _base34(); void _base35(); void _base36(); void _base37(); void _base38(); void _base39(); void _base40();
                    void _base41(); void _base42(); void _base43(); void _base44(); void _base45(); void _base46(); void _base47(); void _base48();
                    void _base49(); void _base50(); void _base51(); void _base52(); void _base53(); void _base54(); void _base55(); void _base56();
                    void _base57(); void _base58();
                    void _addWebResourceResponseReceived();
                    void _removeWebResourceResponseReceived();
                    [PreserveSig] int NavigateWithWebResourceRequest([MarshalAs(UnmanagedType.Interface)] ICoreWebView2WebResourceRequest request);
                    void _addDOMContentLoaded();
                    void _removeDOMContentLoaded();
                    [PreserveSig] int get_CookieManager([MarshalAs(UnmanagedType.IUnknown)] out object cookieManager);
                    [PreserveSig] int get_Environment([MarshalAs(UnmanagedType.IUnknown)] out object environment);
                }

                [ComImport, Guid("b1690564-6f5a-4983-8e48-31d1143fecdb"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2_10 {
                    void _base1(); void _base2(); void _base3(); void _base4(); void _base5(); void _base6(); void _base7(); void _base8();
                    void _base9(); void _base10(); void _base11(); void _base12(); void _base13(); void _base14(); void _base15(); void _base16();
                    void _base17(); void _base18(); void _base19(); void _base20(); void _base21(); void _base22(); void _base23(); void _base24();
                    void _base25(); void _base26(); void _base27(); void _base28(); void _base29(); void _base30(); void _base31(); void _base32();
                    void _base33(); void _base34(); void _base35(); void _base36(); void _base37(); void _base38(); void _base39(); void _base40();
                    void _base41(); void _base42(); void _base43(); void _base44(); void _base45(); void _base46(); void _base47(); void _base48();
                    void _base49(); void _base50(); void _base51(); void _base52(); void _base53(); void _base54(); void _base55(); void _base56();
                    void _base57(); void _base58(); void _base59(); void _base60(); void _base61(); void _base62(); void _base63(); void _base64();
                    void _base65(); void _base66(); void _base67(); void _base68(); void _base69(); void _base70(); void _base71(); void _base72();
                    void _base73(); void _base74(); void _base75(); void _base76(); void _base77(); void _base78(); void _base79(); void _base80();
                    void _base81(); void _base82(); void _base83(); void _base84(); void _base85(); void _base86(); void _base87(); void _base88();
                    void _base89(); void _base90(); void _base91(); void _base92(); void _base93(); void _base94();
                    void add_BasicAuthenticationRequested([MarshalAs(UnmanagedType.Interface)] ICoreWebView2BasicAuthenticationRequestedEventHandler eventHandler, out long token);
                }

                [ComImport, Guid("5b495469-e119-438a-9b18-7604f25f2e49"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2NavigationStartingEventArgs {
                    [PreserveSig] int get_Uri([MarshalAs(UnmanagedType.LPWStr)] out string uri);
                    [PreserveSig] int get_IsUserInitiated([MarshalAs(UnmanagedType.Bool)] out bool isUserInitiated);
                    [PreserveSig] int get_IsRedirected([MarshalAs(UnmanagedType.Bool)] out bool isRedirected);
                    [PreserveSig] int get_RequestHeaders([MarshalAs(UnmanagedType.IUnknown)] out object headers);
                    [PreserveSig] int get_Cancel([MarshalAs(UnmanagedType.Bool)] out bool cancel);
                    [PreserveSig] int put_Cancel([MarshalAs(UnmanagedType.Bool)] bool cancel);
                }

                [ComImport, Guid("30d68b7d-20d9-4752-a9ca-ec8448fbb5c1"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2NavigationCompletedEventArgs {
                    [PreserveSig] int get_IsSuccess([MarshalAs(UnmanagedType.Bool)] out bool isSuccess);
                    [PreserveSig] int get_WebErrorStatus(out int webErrorStatus);
                }

                [ComImport, Guid("34acb11c-fc37-4418-9132-f9c21d1eafb9"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2NewWindowRequestedEventArgs {
                    [PreserveSig] int get_Uri([MarshalAs(UnmanagedType.LPWStr)] out string uri);
                    [PreserveSig] int put_NewWindow([MarshalAs(UnmanagedType.IUnknown)] object newWindow);
                    [PreserveSig] int get_NewWindow([MarshalAs(UnmanagedType.IUnknown)] out object newWindow);
                    [PreserveSig] int put_Handled([MarshalAs(UnmanagedType.Bool)] bool handled);
                }

                [ComImport, Guid("ef05516f-d897-4f9e-b672-d8e2307a3fb0"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2BasicAuthenticationRequestedEventArgs {
                    [PreserveSig] int get_Uri([MarshalAs(UnmanagedType.LPWStr)] out string uri);
                    [PreserveSig] int get_Challenge([MarshalAs(UnmanagedType.LPWStr)] out string challenge);
                    [PreserveSig] int get_Response([MarshalAs(UnmanagedType.Interface)] out ICoreWebView2BasicAuthenticationResponse response);
                    [PreserveSig] int get_Cancel([MarshalAs(UnmanagedType.Bool)] out bool cancel);
                    [PreserveSig] int put_Cancel([MarshalAs(UnmanagedType.Bool)] bool cancel);
                }

                [ComImport, Guid("07023f7d-2d77-4d67-9040-6e7d428c6a40"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2BasicAuthenticationResponse {
                    [PreserveSig] int get_UserName([MarshalAs(UnmanagedType.LPWStr)] out string userName);
                    [PreserveSig] int put_UserName([MarshalAs(UnmanagedType.LPWStr)] string userName);
                    [PreserveSig] int get_Password([MarshalAs(UnmanagedType.LPWStr)] out string password);
                    [PreserveSig] int put_Password([MarshalAs(UnmanagedType.LPWStr)] string password);
                }

                [ComImport, Guid("9adbe429-f36d-432b-9ddc-f8881fbd76e3"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2NavigationStartingEventHandler {
                    void Invoke([MarshalAs(UnmanagedType.Interface)] ICoreWebView2 sender, [MarshalAs(UnmanagedType.Interface)] ICoreWebView2NavigationStartingEventArgs args);
                }

                [ComImport, Guid("d33a35bf-1c49-4f98-93ab-006e0533fe1c"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2NavigationCompletedEventHandler {
                    void Invoke([MarshalAs(UnmanagedType.Interface)] ICoreWebView2 sender, [MarshalAs(UnmanagedType.Interface)] ICoreWebView2NavigationCompletedEventArgs args);
                }

                [ComImport, Guid("d4c185fe-c81c-4989-97af-2d3fa7ab5651"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2NewWindowRequestedEventHandler {
                    void Invoke([MarshalAs(UnmanagedType.Interface)] ICoreWebView2 sender, [MarshalAs(UnmanagedType.Interface)] ICoreWebView2NewWindowRequestedEventArgs args);
                }

                [ComImport, Guid("58b4d6c2-18d4-497e-b39b-9a96533fa278"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2BasicAuthenticationRequestedEventHandler {
                    void Invoke([MarshalAs(UnmanagedType.Interface)] ICoreWebView2 sender, [MarshalAs(UnmanagedType.Interface)] ICoreWebView2BasicAuthenticationRequestedEventArgs args);
                }

                [ComImport, Guid("49511172-cc67-4bca-9923-137112f4c4cc"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
                public interface ICoreWebView2ExecuteScriptCompletedHandler {
                    void Invoke(int errorCode, [MarshalAs(UnmanagedType.LPWStr)] string resultObjectAsJson);
                }

                [StructLayout(LayoutKind.Sequential)]
                public struct RECT { public int left, top, right, bottom; }

                public sealed class Runner : ICoreWebView2EnvironmentCompletedHandler, ICoreWebView2ControllerCompletedHandler,
                    ICoreWebView2NavigationStartingEventHandler, ICoreWebView2NavigationCompletedEventHandler,
                    ICoreWebView2NewWindowRequestedEventHandler, ICoreWebView2BasicAuthenticationRequestedEventHandler,
                    ICoreWebView2ExecuteScriptCompletedHandler, ICoreWebView2WebResourceRequestedEventHandler {
                    private const int MAX_INTERCEPTED = 500;
                    private const int MAX_NATIVE_CAPTURE_CHARS = 1024 * 1024;
                    private const int MAX_PATTERN_MATCH_MILLIS = 20;
                    private const int MAX_INTERCEPT_URL = 8192;
                    private const int MAX_INTERCEPT_METHOD = 16;
                    private const int MAX_INTERCEPT_HEADERS = 64;
                    private const int MAX_INTERCEPT_HEADER_NAME = 128;
                    private const int MAX_INTERCEPT_HEADER_VALUE = 4096;
                    private const int MAX_PATTERN_REGEX = 256;
                    private const int OPERATION_CANCELED = 14;
                    private const int LOGIN_REQUIRED = 17;
                    private const int PROXY_LOGIN_REQUIRED = 18;
                    private readonly Form _form;
                    private readonly string _url;
                    private readonly string _proxyHost;
                    private readonly int _proxyPort;
                    private readonly string _proxyUser;
                    private readonly string _proxyPass;
                    private readonly string[] _domains;
                    private readonly string[] _exact;
                    private readonly string[] _intercept;
                    private readonly bool _headless;
                    private readonly string _pollScript;
                    private readonly string _extractScript;
                    private readonly string _hookScript;
                    private readonly string _initScript;
                    private readonly string _headers;
                    private readonly List<Dictionary<string, object>> _intercepted = new List<Dictionary<string, object>>();
                    private readonly object _interceptLock = new object();
                    private int _interceptedChars;
                    private ICoreWebView2Environment _env;
                    private ICoreWebView2Controller _ctrl;
                    private ICoreWebView2 _wv;
                    private int _evalStage = 0;
                    private bool _proxyAsked = false;
                    private bool _settled = false;
                    public bool Ok = false;
                    public bool Cancelled = false;
                    public string Error = null;
                    public string ResultJson = null;
                    public Dictionary<string, object>[] Intercepted {
                        get { lock (_interceptLock) { return _intercepted.ToArray(); } }
                    }

                    public Runner(Form form, string url, string proxyHost, int proxyPort, string proxyUser, string proxyPass, string[] domains, string[] exact, string[] intercept, bool headless, string pollScript, string extractScript, string hookScript, string initScript, string headers) {
                        _form = form; _url = url; _proxyHost = proxyHost; _proxyPort = proxyPort;
                        _proxyUser = proxyUser; _proxyPass = proxyPass; _domains = domains; _exact = exact;
                        _intercept = intercept ?? new string[0];
                        _headless = headless; _pollScript = pollScript; _extractScript = extractScript; _hookScript = hookScript; _initScript = initScript ?? "";
                        _headers = headers ?? "";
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

                    private bool MatchesAnyPattern(string url) {
                        var clock = Stopwatch.StartNew();
                        for (int i = 0; i < _intercept.Length && clock.ElapsedMilliseconds < MAX_PATTERN_MATCH_MILLIS; i++) {
                            if (MatchesPattern(url, _intercept[i])) return true;
                        }
                        return false;
                    }

                    private static bool MatchesPattern(string url, string raw) {
                        string pattern = (raw ?? "").Trim();
                        if (pattern.Length == 0) return false;
                        Regex regex = null;
                        if (pattern.Length > 3 && pattern.StartsWith("/") && pattern.EndsWith("/i")) {
                            string body = pattern.Substring(1, pattern.Length - 3);
                            if (body.Length <= MAX_PATTERN_REGEX) {
                                try { regex = new Regex(body, RegexOptions.IgnoreCase | RegexOptions.CultureInvariant, TimeSpan.FromMilliseconds(MAX_PATTERN_MATCH_MILLIS)); } catch { regex = null; }
                            }
                        } else if (pattern.Length > 2 && pattern.StartsWith("/") && pattern.EndsWith("/")) {
                            string body = pattern.Substring(1, pattern.Length - 2);
                            if (body.Length <= MAX_PATTERN_REGEX) {
                                try { regex = new Regex(body, RegexOptions.CultureInvariant, TimeSpan.FromMilliseconds(MAX_PATTERN_MATCH_MILLIS)); } catch { regex = null; }
                            }
                        }
                        if (regex != null) {
                            try { return regex.IsMatch(url); } catch (RegexMatchTimeoutException) { return false; }
                        }
                        return url.IndexOf(pattern, StringComparison.OrdinalIgnoreCase) >= 0;
                    }

                    private static string NormalizeMethod(string method) {
                        string value = (method ?? "").Trim().ToUpperInvariant();
                        if (value.Length > MAX_INTERCEPT_METHOD) value = value.Substring(0, MAX_INTERCEPT_METHOD);
                        return value.Length == 0 ? "GET" : value;
                    }

                    private static bool IsHeaderName(string name) {
                        for (int i = 0; i < name.Length; i++) {
                            char c = name[i];
                            bool ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') ||
                                c == '!' || c == '#' || c == '$' || c == '%' || c == '&' || c == '\'' || c == '*' || c == '+' ||
                                c == '-' || c == '.' || c == '^' || c == '_' || c == '`' || c == '|' || c == '~';
                            if (!ok) return false;
                        }
                        return true;
                    }

                    private static void AddCapturedHeader(Dictionary<string, string> headers, string rawName, string rawValue) {
                        string name = (rawName ?? "").Trim();
                        if (name.Length == 0 || name.Length > MAX_INTERCEPT_HEADER_NAME || !IsHeaderName(name)) return;
                        if (string.Equals(name, "Proxy-Authorization", StringComparison.OrdinalIgnoreCase) ||
                            string.Equals(name, "Proxy-Authenticate", StringComparison.OrdinalIgnoreCase)) return;
                        string value = rawValue ?? "";
                        if (value.Length > MAX_INTERCEPT_HEADER_VALUE) return;
                        for (int i = 0; i < value.Length; i++) {
                            char c = value[i];
                            if (c < 0x20 && c != '\t') return;
                        }
                        headers[name] = value.Trim();
                    }

                    private Dictionary<string, string> ReadRequestHeaders(ICoreWebView2WebResourceRequest request) {
                        var result = new Dictionary<string, string>();
                        ICoreWebView2HttpRequestHeaders headers = null;
                        ICoreWebView2HttpHeadersCollectionIterator iterator = null;
                        try {
                            if (request.get_Headers(out headers) < 0 || headers == null) return result;
                            if (headers.get_Iterator(out iterator) < 0 || iterator == null) return result;
                            int examined = 0;
                            while (result.Count < MAX_INTERCEPT_HEADERS && examined < 1024) {
                                bool hasCurrent;
                                if (iterator.get_HasCurrentHeader(out hasCurrent) < 0 || !hasCurrent) break;
                                string name;
                                string value;
                                if (iterator.GetCurrentHeader(out name, out value) < 0) break;
                                AddCapturedHeader(result, name, value);
                                examined++;
                                bool hasNext;
                                if (iterator.MoveNext(out hasNext) < 0 || !hasNext) break;
                            }
                        } catch {
                        } finally {
                            if (iterator != null) Marshal.ReleaseComObject(iterator);
                            if (headers != null) Marshal.ReleaseComObject(headers);
                        }
                        return result;
                    }

                    // The request the browser sends again after the proxy's login has lost the headers of the first one.
                    private void KeepInitialHeaders(ICoreWebView2WebResourceRequestedEventArgs args) {
                        if (_settled || string.IsNullOrEmpty(_headers)) return;
                        ICoreWebView2WebResourceRequest request = null;
                        ICoreWebView2HttpRequestHeaders headers = null;
                        try {
                            if (args.get_Request(out request) < 0 || request == null) return;
                            string raw;
                            Uri asked;
                            if (request.get_Uri(out raw) < 0 || !Uri.TryCreate(raw, UriKind.Absolute, out asked)) return;
                            if (asked.GetLeftPart(UriPartial.Query) != new Uri(_url).GetLeftPart(UriPartial.Query)) return;
                            if (request.get_Headers(out headers) < 0 || headers == null) return;
                            foreach (var line in _headers.Split(new[] { '\r', '\n' }, StringSplitOptions.RemoveEmptyEntries)) {
                                int colon = line.IndexOf(':');
                                if (colon > 0) headers.SetHeader(line.Substring(0, colon), line.Substring(colon + 1).Trim());
                            }
                        } catch (Exception e) {
                            Console.Error.WriteLine(e);
                        } finally {
                            if (headers != null) Marshal.ReleaseComObject(headers);
                        }
                    }

                    public void Invoke(ICoreWebView2 sender, ICoreWebView2WebResourceRequestedEventArgs args) {
                        if (args == null) return;
                        KeepInitialHeaders(args);
                        if (_intercept.Length == 0) return;
                        lock (_interceptLock) {
                            if (_intercepted.Count >= MAX_INTERCEPTED || _interceptedChars >= MAX_NATIVE_CAPTURE_CHARS) return;
                        }
                        try {
                            ICoreWebView2WebResourceRequest request;
                            if (args.get_Request(out request) < 0 || request == null) return;
                            string rawUrl;
                            if (request.get_Uri(out rawUrl) < 0) return;
                            string url = (rawUrl ?? "").Trim();
                            if (url.Length == 0 || url.Length > MAX_INTERCEPT_URL) return;
                            if (!IsUrlAllowed(url) || !MatchesAnyPattern(url)) return;
                            string method;
                            request.get_Method(out method);
                            method = NormalizeMethod(method);
                            var headers = ReadRequestHeaders(request);
                            int chars = url.Length + method.Length;
                            foreach (var header in headers) chars += header.Key.Length + header.Value.Length;
                            lock (_interceptLock) {
                                if (_intercepted.Count >= MAX_INTERCEPTED || chars > MAX_NATIVE_CAPTURE_CHARS - _interceptedChars) return;
                                var entry = new Dictionary<string, object>();
                                entry["url"] = url;
                                entry["method"] = method;
                                entry["headers"] = headers;
                                _intercepted.Add(entry);
                                _interceptedChars += chars;
                            }
                        } catch {
                            // Observation must never break the browser's fetch or navigation.
                        }
                    }

                    // An exception in an event would leave the window open until the timeout, so it ends the run with its reason.
                    public void Fail(string error) {
                        if (Error == null) Error = error;
                        _form.Close();
                    }

                    private void Guard(Action action) {
                        try { action(); } catch (Exception e) { Console.Error.WriteLine(e); Fail("WebView2 failed: " + e.GetType().Name); }
                    }

                    public void Start(string loader, string arguments, string storageDir) { Guard(() => CreateEnvironment(loader, arguments, storageDir)); }

                    private void CreateEnvironment(string loader, string arguments, string storageDir) {
                        if (LoadLibraryW(loader) == IntPtr.Zero) { Fail("WebView2Loader.dll did not load: error " + Marshal.GetLastWin32Error()); return; }
                        int hr = CreateCoreWebView2EnvironmentWithOptions(null, storageDir, new Options(arguments), this);
                        if (hr < 0) { Fail("WebView2 CreateEnvironment failed: 0x" + hr.ToString("X8")); }
                    }

                    public void Invoke(int errorCode, ICoreWebView2Environment env) {
                        if (errorCode != 0 || env == null) { Fail("WebView2 environment error: 0x" + errorCode.ToString("X8")); return; }
                        _env = env;
                        Guard(() => env.CreateCoreWebView2Controller(_form.Handle, this));
                    }

                    public void Invoke(int errorCode, ICoreWebView2Controller ctrl) {
                        if (errorCode != 0 || ctrl == null) { Fail("WebView2 controller error: 0x" + errorCode.ToString("X8")); return; }
                        _ctrl = ctrl;
                        Guard(OpenPage);
                    }

                    private void OpenPage() {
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
                        if (wv10 == null) { Fail("WebView2 runtime cannot sign in to the app's proxy"); return; }
                        wv10.add_BasicAuthenticationRequested(this, out t);
                        if (_intercept.Length > 0 || !string.IsNullOrEmpty(_headers)) {
                            try {
                                int filterResult = _wv.AddWebResourceRequestedFilter("*", 0);
                                if (filterResult >= 0) _wv.add_WebResourceRequested(this, out t);
                            } catch {
                                // Keep the fetch/XHR hook fallback if native observation cannot be installed.
                            }
                        }
                        _wv.AddScriptToExecuteOnDocumentCreated(_hookScript, null);
                        if (!string.IsNullOrEmpty(_initScript)) _wv.AddScriptToExecuteOnDocumentCreated(_initScript, null);
                        if (!string.IsNullOrEmpty(_headers)) {
                            var env2 = _env as ICoreWebView2Environment2;
                            var wv2 = _wv as ICoreWebView2_2;
                            if (env2 == null || wv2 == null) { Fail("WebView2 runtime cannot send initial request headers"); return; }
                            ICoreWebView2WebResourceRequest request;
                            int hr = env2.CreateWebResourceRequest(_url, "GET", IntPtr.Zero, _headers, out request);
                            if (hr < 0 || request == null) { Fail("WebView2 CreateWebResourceRequest failed: 0x" + hr.ToString("X8")); return; }
                            int nav = wv2.NavigateWithWebResourceRequest(request);
                            if (nav < 0) { Fail("WebView2 NavigateWithWebResourceRequest failed: 0x" + nav.ToString("X8")); return; }
                        } else {
                            _wv.Navigate(_url);
                        }
                    }

                    public void Invoke(ICoreWebView2 sender, ICoreWebView2NavigationStartingEventArgs args) { Guard(() => CheckAddress(args)); }

                    private void CheckAddress(ICoreWebView2NavigationStartingEventArgs args) {
                        string uri; args.get_Uri(out uri);
                        if (uri != "about:blank" && !IsUrlAllowed(uri)) args.put_Cancel(true);
                    }

                    public void Invoke(ICoreWebView2 sender, ICoreWebView2NewWindowRequestedEventArgs args) {
                        args.put_Handled(true);
                    }

                    public void Invoke(ICoreWebView2 sender, ICoreWebView2BasicAuthenticationRequestedEventArgs args) { Guard(() => SignIn(args)); }

                    private void SignIn(ICoreWebView2BasicAuthenticationRequestedEventArgs args) {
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

                    public void Invoke(ICoreWebView2 sender, ICoreWebView2NavigationCompletedEventArgs args) { Guard(() => ReadPage(args)); }

                    private void ReadPage(ICoreWebView2NavigationCompletedEventArgs args) {
                        if (!_headless) return;
                        bool loaded;
                        int status;
                        args.get_IsSuccess(out loaded);
                        args.get_WebErrorStatus(out status);
                        if (!loaded && status == OPERATION_CANCELED) return;
                        // The proxy asks for its login on the first request, and the browser then sends the page's request again.
                        if (!loaded && status == PROXY_LOGIN_REQUIRED && !_proxyAsked) { _proxyAsked = true; return; }
                        _settled = true;
                        // A page that came with an HTTP error has status 0, or 17 for a 401, and is read like any other.
                        if (!loaded && status != 0 && status != LOGIN_REQUIRED) { Fail("WebView2 did not load the page: web error " + status); return; }
                        if (!string.IsNullOrEmpty(_pollScript)) {
                            _evalStage = 1;
                            _wv.ExecuteScript(_pollScript, this);
                        } else {
                            _evalStage = 2;
                            _wv.ExecuteScript(_extractScript, this);
                        }
                    }

                    public void Invoke(int errorCode, string resultJson) { Guard(() => TakeResult(resultJson)); }

                    private void TakeResult(string resultJson) {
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
                            if (resultJson == $pendingLiteral) {
                                if (_form.IsDisposed) return;
                                var timer = new System.Windows.Forms.Timer { Interval = 50 };
                                timer.Tick += (s, e) => { timer.Stop(); timer.Dispose(); if (!_form.IsDisposed) _wv.ExecuteScript(_extractScript, this); };
                                timer.Start();
                                return;
                            }
                            Ok = true;
                            ResultJson = resultJson;
                            _form.Close();
                        }
                    }

                    public void Close() {
                        if (_ctrl != null) _ctrl.Close();
                    }

                    public void FinishInteractive() {
                        if (_wv == null || _evalStage == 2) return;
                        _evalStage = 2;
                        _wv.ExecuteScript(_extractScript, this);
                    }
                }
            }
            '@
            ${'$'}assembly = Join-Path ${'$'}PSScriptRoot 'TybaWebView2Host.dll'
            if (-not (Test-Path -LiteralPath ${'$'}assembly)) {
                ${'$'}null = Add-Type -TypeDefinition ${'$'}code -ReferencedAssemblies System.Windows.Forms,System.Drawing,System -OutputAssembly ${'$'}assembly -PassThru
            }
            if (-not ('TybaWebView2Host' -as [type])) {
                Add-Type -Path ${'$'}assembly
            }
            # The user's own overrides must not take the page off the proxy.
            Remove-Item Env:WEBVIEW2_* -ErrorAction SilentlyContinue
            ${'$'}form = New-Object System.Windows.Forms.Form
            ${'$'}form.Text = [string]${'$'}cmd['title']
            ${'$'}form.Size = New-Object System.Drawing.Size(1024, 720)
            ${'$'}headless = ([string]${'$'}cmd['mode'] -eq 'headless')
            if (${'$'}headless) {
                ${'$'}form.ShowInTaskbar = ${'$'}false
                ${'$'}form.WindowState = [System.Windows.Forms.FormWindowState]::Minimized
                ${'$'}form.Opacity = 0
            }
            [string[]]${'$'}domains = @(${'$'}cmd['domains'] | ForEach-Object { [string]${'$'}_ })
            [string[]]${'$'}exact = @(${'$'}cmd['exactHosts'] | ForEach-Object { [string]${'$'}_ })
            [string[]]${'$'}intercept = @(${'$'}cmd['intercept'] | ForEach-Object { [string]${'$'}_ })
            ${'$'}runner = [TybaWebView2Host+Runner]::new(
                ${'$'}form, [string]${'$'}cmd['url'], [string]${'$'}cmd['proxyHost'], [int]${'$'}cmd['proxyPort'],
                [string]${'$'}cmd['proxyUser'], [string]${'$'}cmd['proxyPassword'], ${'$'}domains, ${'$'}exact, ${'$'}intercept,
                ${'$'}headless, [string]${'$'}request['pollScript'], [string]${'$'}request['extractScript'], [string]${'$'}request['hookScript'], [string]${'$'}request['initScript'], ${'$'}headerText
            )
            if (-not ${'$'}headless) {
                ${'$'}done = New-Object System.Windows.Forms.Button
                ${'$'}done.Text = 'Done'
                ${'$'}done.Dock = [System.Windows.Forms.DockStyle]::Top
                ${'$'}done.Height = 36
                ${'$'}done.Add_Click({ ${'$'}runner.FinishInteractive() })
                ${'$'}form.Controls.Add(${'$'}done)
                ${'$'}form.Add_FormClosing({ if (-not ${'$'}runner.Ok -and -not ${'$'}runner.Error) { ${'$'}runner.Cancelled = ${'$'}true } })
            }
            ${'$'}form.Add_Shown({ ${'$'}runner.Start([string]${'$'}request['loader'], [string]${'$'}request['browserArgs'], [string]${'$'}cmd['storageDir']) })
            try {
                [System.Windows.Forms.Application]::Run(${'$'}form)
            } finally {
                ${'$'}runner.Close()
                ${'$'}form.Dispose()
            }
            if (${'$'}runner.Cancelled) {
                Write-Output (${'$'}ser.Serialize(@{ ok = ${'$'}true; cancelled = ${'$'}true }))
            } elseif (${'$'}runner.Ok -and ${'$'}runner.ResultJson) {
                ${'$'}payload = ${'$'}ser.DeserializeObject(${'$'}ser.DeserializeObject(${'$'}runner.ResultJson))
                ${'$'}native = @(${'$'}runner.Intercepted)
                Write-Output (${'$'}ser.Serialize(@{ ok = ${'$'}true; url = ${'$'}payload['url']; html = ${'$'}payload['html']; scriptResult = ${'$'}payload['scriptResult']; scriptError = ${'$'}payload['scriptError']; userAgent = ${'$'}payload['userAgent']; pageCookie = ${'$'}payload['pageCookie']; cookieJarRead = ${'$'}false; intercepted = @(${'$'}payload['intercepted']); nativeIntercepted = ${'$'}native }))
            } else {
                ${'$'}message = ${'$'}runner.Error
                if (-not ${'$'}message) { ${'$'}message = 'WebView2 exited without a result' }
                Write-Output (${'$'}ser.Serialize(@{ ok = ${'$'}false; error = ${'$'}message }))
            }
        """.trimIndent()
    }

    fun run(command: HelperCommand): HelperResult {
        if (DesktopOs.current() != DesktopOs.WINDOWS) {
            return HelperResult(ok = false, error = "WebView2Driver runs on Windows only")
        }
        val loader = webView2Loader()
        val missing = missing()
        if (loader == null || missing != null) return HelperResult(ok = false, error = missing)
        File(command.storageDir).mkdirs()
        val cache = System.getenv(WEBVIEW2_WORKER_CACHE)?.let(::File)?.takeIf { it.isAbsolute && it.isDirectory }
            ?: return HelperResult(ok = false, error = "WebView2 worker cache is unavailable")
        val script = cache.resolve("WebView2.ps1")
        if (!script.exists()) script.writeText(buildWebView2Script())
        val builder = ProcessBuilder(
            "powershell.exe",
            "-NoProfile",
            "-NonInteractive",
            "-STA",
            "-ExecutionPolicy",
            "RemoteSigned",
            "-File",
            script.absolutePath,
        )
        val stdin = helperJson.encodeToString(RequestData.serializer(), requestData(command, loader.absolutePath)) + "\n"
        val run = runCaptured(builder, stdin, command.timeoutMillis?.plus(PROCESS_GRACE_MILLIS))
        return when {
            run.timedOut -> HelperResult(ok = false, error = "WebView2 timed out after ${command.timeoutMillis}ms", detail = run.stderr)
            run.exitCode != 0 || run.stdout.isEmpty() -> HelperResult(ok = false, error = "WebView2 exited with code ${run.exitCode}", detail = run.stderr)
            else -> decodeResult(run.stdout).withDetail(run.stderr)
        }
    }

    internal fun decodeResult(json: String): HelperResult {
        val payload = helperJson.parseToJsonElement(json).jsonObject
        val decoded = helperJson.decodeFromJsonElement(HelperResult.serializer(), payload)
        val native = payload["nativeIntercepted"]?.let { element ->
            runCatching { helperJson.decodeFromJsonElement<List<InterceptedRequest>>(element) }
                .getOrDefault(emptyList())
        }.orEmpty()
        val merged = mergeInterceptedRequests(
            native.map(::withoutProxyCredentials),
            decoded.intercepted.map(::withoutProxyCredentials),
            preferScript = true,
        )
        return decoded.copy(intercepted = merged)
    }

    private fun withoutProxyCredentials(entry: InterceptedRequest): InterceptedRequest {
        val headers = entry.headers.filterKeys {
            !it.equals("Proxy-Authorization", ignoreCase = true) && !it.equals("Proxy-Authenticate", ignoreCase = true)
        }
        return if (headers.size == entry.headers.size) entry else entry.copy(headers = headers)
    }
}
