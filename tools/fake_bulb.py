"""Fausse ampoule Tuya pour les tests : python fake_bulb.py 3.3|3.4|3.5 PORT (nécessite tinytuya)."""
import hmac, json, os, socket, sys
from hashlib import sha256

import tinytuya
from tinytuya.core import command_types as CT, header as H
from tinytuya.core.crypto_helper import AESCipher
from tinytuya.core.message_helper import TuyaMessage, pack_message, parse_header, unpack_message

VERSION, PORT = sys.argv[1], int(sys.argv[2])
KEY = b"0123456789abcdef"
HEADER = VERSION.encode() + bytes(12)
dps = {"20": True, "21": "white", "22": 505, "23": 500, "24": "000003e803e8"}


def serve(conn):
    key, local, remote = KEY, None, None
    new = VERSION != "3.3"

    def exact(n):
        data = b""
        while len(data) < n:
            chunk = conn.recv(n - len(data))
            if not chunk:
                raise EOFError
            data += chunk
        return data

    def reply(seq, cmd, body, key):
        if VERSION == "3.5":
            conn.sendall(pack_message(TuyaMessage(seq, cmd, 0, body, 0, True, H.PREFIX_6699_VALUE, True), hmac_key=key))
            return
        payload = bytes(4) + AESCipher(key).encrypt(body, False) if body else bytes(4)
        conn.sendall(pack_message(TuyaMessage(seq, cmd, 0, payload, 0, True, H.PREFIX_55AA_VALUE, None), hmac_key=key if new else None))

    while True:
        size = 18 if VERSION == "3.5" else 16
        head = exact(size)
        info = parse_header(head)
        msg = unpack_message(head + exact(info.total_length - size), hmac_key=key if new else None, header=info, no_retcode=True)
        assert msg.crc_good, "mauvaise clé"
        body = msg.payload
        if VERSION == "3.4":
            body = AESCipher(key).decrypt(body, False, decode_text=False)
        if body.startswith(HEADER):
            body = body[15:]
        if VERSION == "3.3":
            body = AESCipher(key).decrypt(body, False, decode_text=False)
        if msg.cmd == CT.SESS_KEY_NEG_START:
            local, remote = body, os.urandom(16)
            reply(msg.seqno, CT.SESS_KEY_NEG_RESP, remote + hmac.new(KEY, local, sha256).digest(), key)
        elif msg.cmd == CT.SESS_KEY_NEG_FINISH:
            assert body == hmac.new(KEY, remote, sha256).digest()
            mixed = bytes(a ^ b for a, b in zip(local, remote))
            cipher = AESCipher(KEY)
            key = cipher.encrypt(mixed, False, pad=False) if VERSION == "3.4" else cipher.encrypt(mixed, use_base64=False, pad=False, iv=local[:12])[12:28]
        elif msg.cmd == CT.HEART_BEAT:
            reply(msg.seqno, msg.cmd, b"", key)
        elif msg.cmd in (CT.DP_QUERY, CT.DP_QUERY_NEW):
            reply(msg.seqno, msg.cmd, json.dumps({"dps": dps}).encode(), key)
        elif msg.cmd in (CT.CONTROL, CT.CONTROL_NEW):
            data = json.loads(body)
            changed = data["data"]["dps"] if new else data["dps"]
            dps.update(changed)
            print("SET", json.dumps(changed), flush=True)
            reply(msg.seqno, msg.cmd, b"", key)
            push = {"protocol": 4, "data": {"dps": changed}} if new else {"dps": changed}
            text = json.dumps(push).encode()
            if VERSION == "3.3":
                payload = bytes(4) + HEADER + AESCipher(key).encrypt(text, False)
                conn.sendall(pack_message(TuyaMessage(0, CT.STATUS, 0, payload, 0, True, H.PREFIX_55AA_VALUE, None)))
            else:
                reply(0, CT.STATUS, HEADER + text, key)


server = socket.create_server(("127.0.0.1", PORT))
print("READY", flush=True)
while True:
    client, _ = server.accept()
    try:
        serve(client)
    except (EOFError, ConnectionError, AssertionError) as e:
        print("END", repr(e), flush=True)
    client.close()
