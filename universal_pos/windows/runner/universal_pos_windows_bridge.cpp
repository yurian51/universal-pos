#include "universal_pos_windows_bridge.h"

#ifdef _WIN32
#include <winsock2.h>
#include <ws2tcpip.h>
#include <windows.h>
#pragma comment(lib, "ws2_32.lib")
#endif

namespace universal_pos {

WindowsDiagnostics UniversalPosWindowsBridge::CollectDiagnostics() {
  WindowsDiagnostics diag;
#ifdef _WIN32
  char computerName[MAX_COMPUTERNAME_LENGTH + 1] = {0};
  DWORD size = sizeof(computerName);
  if (GetComputerNameA(computerName, &size)) {
    diag.machine_name = std::string(computerName);
  } else {
    diag.machine_name = "Windows-POS-Workstation";
  }
  diag.os_version = "Windows NT (Win32 API)";
  diag.printer_spooler_available = true;
  diag.keystore_dpapi_supported = true;
#else
  diag.machine_name = "Windows-Target-Uncompiled";
  diag.os_version = "Windows API";
#endif
  return diag;
}

WindowsBridgePrintResult UniversalPosWindowsBridge::SendRawTcpEscPos(
    const std::string& host,
    uint16_t port,
    const std::vector<uint8_t>& payload) {
  if (host.empty() || payload.empty()) {
    return {false, 0, "INVALID_ARGUMENT: host and payload required"};
  }
#ifdef _WIN32
  WSADATA wsaData;
  if (WSAStartup(MAKEWORD(2, 2), &wsaData) != 0) {
    return {false, 0, "HARDWARE_FAILURE: WSAStartup failed"};
  }
  SOCKET sock = socket(AF_INET, SOCK_STREAM, IPPROTO_TCP);
  if (sock == INVALID_SOCKET) {
    WSACleanup();
    return {false, 0, "HARDWARE_FAILURE: Unable to open WinSock TCP socket"};
  }
  sockaddr_in addr{};
  addr.sin_family = AF_INET;
  addr.sin_port = htons(port);
  inet_pton(AF_INET, host.c_str(), &addr.sin_addr);

  if (connect(sock, reinterpret_cast<sockaddr*>(&addr), sizeof(addr)) == SOCKET_ERROR) {
    closesocket(sock);
    WSACleanup();
    return {false, 0, "DISCONNECTED: Printer TCP connect failed"};
  }
  int sent = send(sock, reinterpret_cast<const char*>(payload.data()),
                  static_cast<int>(payload.size()), 0);
  closesocket(sock);
  WSACleanup();
  if (sent == SOCKET_ERROR) {
    return {false, 0, "DISCONNECTED: Printer socket write failed"};
  }
  return {true, sent, "Delivered bytes via WinSock2 TCP"};
#else
  return {false, 0, "UNSUPPORTED: Non-Win32 build environment"};
#endif
}

}  // namespace universal_pos
