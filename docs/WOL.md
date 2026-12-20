# Wake-on-LAN requirements

A powered-off PC cannot receive DeskBridge internet commands. WoL only works when:

1. BIOS/UEFI has Wake-on-LAN enabled.
2. The NIC supports magic packets and remains powered for WoL.
3. The MAC address is stored on the DeskBridge device record.
4. A network path can deliver the magic packet (usually same LAN/broadcast domain, or a configured relay).

DeskBridge records a WoL request and notifies online agents/relays. It does not claim remote power-on across arbitrary NATs without those conditions.
