#ifndef UNIVERSAL_POS_LINUX_BRIDGE_H_
#define UNIVERSAL_POS_LINUX_BRIDGE_H_

#include <cstdint>
#include <string>
#include <vector>

namespace universal_pos {

struct LinuxPrintResult {
  bool confirmed;
  int bytes_transferred;
  std::string message;
};

struct LinuxDeviceInfo {
  std::string platform = "linux";
  std::string hostname;
  std::string os_release;
  bool cups_available = false;
};

class UniversalPosLinuxBridge {
 public:
  LinuxDeviceInfo CollectDiagnostics();
  LinuxPrintResult SendRawTcpEscPos(
      const std::string& host,
      uint16_t port,
      const std::vector<uint8_t>& payload);
};

}  // namespace universal_pos

#endif  // UNIVERSAL_POS_LINUX_BRIDGE_H_
