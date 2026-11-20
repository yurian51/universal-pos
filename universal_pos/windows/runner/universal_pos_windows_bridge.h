#ifndef UNIVERSAL_POS_WINDOWS_BRIDGE_H_
#define UNIVERSAL_POS_WINDOWS_BRIDGE_H_

#include <string>
#include <vector>
#include <cstdint>

namespace universal_pos {

struct WindowsBridgePrintResult {
  bool confirmed;
  int bytes_transferred;
  std::string message;
};

struct WindowsDiagnostics {
  std::string platform = "windows";
  std::string machine_name;
  std::string os_version;
  bool printer_spooler_available = false;
  bool keystore_dpapi_supported = true;
};

class UniversalPosWindowsBridge {
 public:
  WindowsDiagnostics CollectDiagnostics();
  WindowsBridgePrintResult SendRawTcpEscPos(
      const std::string& host,
      uint16_t port,
      const std::vector<uint8_t>& payload);
};

}  // namespace universal_pos

#endif  // UNIVERSAL_POS_WINDOWS_BRIDGE_H_
