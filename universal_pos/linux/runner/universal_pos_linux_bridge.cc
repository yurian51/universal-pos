#include "universal_pos_linux_bridge.h"

#ifdef __linux__
#include <arpa/inet.h>
#include <sys/socket.h>
#include <sys/utsname.h>
#include <unistd.h>
#endif

namespace universal_pos {

LinuxDeviceInfo UniversalPosLinuxBridge::CollectDiagnostics() {
  LinuxDeviceInfo info;
#ifdef __linux__
  char hostbuf[256] = {0};
  gethostname(hostbuf, sizeof(hostbuf) - 1);
  info.hostname = std::string(hostbuf);
  struct utsname u {};
  if (uname(&u) == 0) {
    info.os_release = std::string(u.sysname) + " " + std::string(u.release);
  } else {
    info.os_release = "Linux";
  }
  info.cups_available = access("/usr/sbin/cupsd", F_OK) == 0;
#endif
  return info;
}

LinuxPrintResult UniversalPosLinuxBridge::SendRawTcpEscPos(
    const std::string& host,
    uint16_t port,
    const std::vector<uint8_t>& payload) {
  if (host.empty() || payload.empty()) {
    return {false, 0, "INVALID_ARGUMENT: host and payload required"};
  }
#ifdef __linux__
  int fd = socket(AF_INET, SOCK_STREAM, 0);
  if (fd < 0) return {false, 0, "HARDWARE_FAILURE: socket() failed"};
  sockaddr_in addr{};
  addr.sin_family = AF_INET;
  addr.sin_port = htons(port);
  if (inet_pton(AF_INET, host.c_str(), &addr.sin_addr) <= 0) {
    close(fd);
    return {false, 0, "INVALID_ARGUMENT: invalid IPv4 host"};
  }
  if (connect(fd, reinterpret_cast<sockaddr*>(&addr), sizeof(addr)) < 0) {
    close(fd);
    return {false, 0, "DISCONNECTED: TCP connection failed"};
  }
  ssize_t written = send(fd, payload.data(), payload.size(), 0);
  close(fd);
  if (written < 0) return {false, 0, "DISCONNECTED: write failed"};
  return {true, static_cast<int>(written), "Flushed bytes over POSIX TCP"};
#else
  return {false, 0, "UNSUPPORTED"};
#endif
}

}  // namespace universal_pos
