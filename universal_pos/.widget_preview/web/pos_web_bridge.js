// UNIVERSAL POS Web Browser Capability Bridge (WebUSB / WebAuthn / IndexedDB / Navigator)
export const UniversalPosWebBridge = {
  async getDiagnostics(operationId) {
    return {
      operationId,
      platform: 'web',
      deviceModel: navigator.userAgent,
      osVersion: navigator.platform || 'Browser',
      appId: 'space.altavox.universalpos.web',
      online: navigator.onLine,
      transport: navigator.onLine ? 'BROWSER_HTTP' : 'OFFLINE',
      capabilities: {
        webUsb: typeof navigator.usb !== 'undefined',
        webSerial: typeof navigator.serial !== 'undefined',
        webNfc: typeof window.NDEFReader !== 'undefined',
        webAuthn: typeof window.PublicKeyCredential !== 'undefined',
      },
    };
  },

  async printEscPosWebUsb(operationId, payloadBytes) {
    if (typeof navigator.usb === 'undefined') {
      return {
        operationId,
        confirmed: false,
        error: {
          code: 'UNSUPPORTED',
          message: 'WebUSB is unavailable in this browser context; use browser print or local print relay.',
          retryable: false,
        },
      };
    }
    return {
      operationId,
      confirmed: false,
      error: {
        code: 'NOT_CONFIGURED',
        message: 'Select and authorize a USB thermal printer device via navigator.usb.requestDevice().',
        retryable: true,
      },
    };
  },
};
