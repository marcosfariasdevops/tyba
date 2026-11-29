# why: the MSI shortcut and tyba.bat must start the JVM the same way, or the MSI loses WireGuard and the heap cap (#379).
# Sourced, not run. $1 is the install folder prefix and ends in a separator; one argument per line.
windows_jvm_args() {
  d=$1
  printf '%s\n' --enable-native-access=ALL-UNNAMED -Xmx768m -XX:G1PeriodicGCInterval=60000 -XX:MinHeapFreeRatio=10 \
    -XX:MaxHeapFreeRatio=30 -XX:+UseCompactObjectHeaders "-Djna.library.path=${d}lib" "-Dmpv.kmp.native.dir=${d}lib" \
    "-Dtyba.wireproxy=${d}lib\\wireproxy.exe"
}
