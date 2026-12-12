import Foundation

var lock = TransferWakeLock()
func event(_ direction: String, _ id: String, _ state: String) -> String {
    #"{"type":"transfer","direction":"\#(direction)","id":"\#(id)","state":"\#(state)"}"#
}
lock.isActive = true
assert(!lock.shouldKeepAwake)
lock.update(#"{"type":"qr","mode":"send"}"#)
assert(lock.shouldKeepAwake)
lock.update(#"{"type":"qr","mode":"off"}"#)
assert(!lock.shouldKeepAwake)
lock.update(#"{"type":"qr","mode":"receive"}"#)
assert(lock.shouldKeepAwake)
lock.update(event("incoming", "qr", "consent"))
lock.update(#"{"type":"qr","mode":"off"}"#)
assert(lock.shouldKeepAwake)
lock.update(event("incoming", "qr", "cancelled"))
assert(!lock.shouldKeepAwake)
lock.startOutgoing(#"{"action":"send","id":""}"#)
assert(!lock.shouldKeepAwake)
lock.startOutgoing(#"{"action":"send","id":"1"}"#)
assert(lock.shouldKeepAwake)
lock.update(event("incoming", "2", "consent"))
lock.update(event("outgoing", "1", "finished"))
assert(lock.shouldKeepAwake)
lock.isActive = false
assert(!lock.shouldKeepAwake)
lock.isActive = true
assert(lock.shouldKeepAwake)
lock.update(event("incoming", "2", "receiving"))
lock.update(event("incoming", "2", "failed"))
assert(!lock.shouldKeepAwake)
lock.update(event("incoming", "3", "connecting"))
assert(lock.shouldKeepAwake)
lock.update(event("incoming", "3", "cancelled"))
assert(!lock.shouldKeepAwake)
lock.update(event("outgoing", "4", "waiting"))
lock.background()
lock.isActive = true
assert(lock.shouldKeepAwake)
lock.update(event("outgoing", "4", "finished"))
assert(!lock.shouldKeepAwake)
lock.update("invalid")
assert(!lock.shouldKeepAwake)
lock.update(event("incoming", "photo", "saving"))
assert(lock.shouldKeepAwake)
lock.background()
assert(!lock.shouldKeepAwake)
lock.isActive = true
assert(lock.shouldKeepAwake)
lock.update(event("incoming", "photo", "finished"))
assert(!lock.shouldKeepAwake)
lock.update(event("incoming", "photo2", "saving"))
lock.background()
lock.update(event("incoming", "photo2", "finished"))
lock.isActive = true
assert(!lock.shouldKeepAwake)
print("TransferWakeLock tests passed")
