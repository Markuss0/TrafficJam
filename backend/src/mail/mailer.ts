/** Sending e-mail is behind this interface, so a real provider can be plugged in without other changes. */
export interface Mailer {
  send(to: string, subject: string, text: string): Promise<void>;
}

/**
 * Test mode while there is no mail provider: the mail only appears in the server window.
 * Reset codes end up in the server log this way, so a real provider has to replace it before going live.
 */
export class ConsoleMailer implements Mailer {
  async send(to: string, subject: string, text: string): Promise<void> {
    console.log(`[Mail-Testmodus] An: ${to}\nBetreff: ${subject}\n${text}`);
  }
}
