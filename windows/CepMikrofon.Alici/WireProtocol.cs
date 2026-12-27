using System.Buffers.Binary;
using System.Security.Cryptography;

namespace CepMikrofon.Alici;

internal static class WireProtocol
{
    public const int Port = 46581, HeaderLength = 17, FrameLength = 960, TagLength = 16;
    public const int Magic = 0x434D3031;
    public const byte Sound = 1, Stop = 2;

    public static string EncodeKey(byte[] key) => Convert.ToBase64String(key).TrimEnd('=').Replace('+', '-').Replace('/', '_');

    public static bool TryDecode(AesGcm cipher, ReadOnlySpan<byte> packet, out ulong session,
        out int sequence, out byte type, out byte[] audio)
    {
        session = 0; sequence = -1; type = 0; audio = Array.Empty<byte>();
        if (packet.Length < HeaderLength + TagLength ||
            BinaryPrimitives.ReadInt32BigEndian(packet) != Magic) return false;
        session = BinaryPrimitives.ReadUInt64BigEndian(packet.Slice(4,8));
        sequence = BinaryPrimitives.ReadInt32BigEndian(packet.Slice(12,4));
        type = packet[16];
        if (sequence < 0 || (type != Sound && type != Stop)) return false;
        int size = type == Sound ? FrameLength : 0;
        if (packet.Length != HeaderLength + size + TagLength) return false;
        try
        {
            audio = new byte[size];
            cipher.Decrypt(packet.Slice(4,12), packet.Slice(HeaderLength,size),
                packet.Slice(HeaderLength+size,TagLength), audio, packet[..HeaderLength]);
            return true;
        }
        catch (CryptographicException) { audio = Array.Empty<byte>(); return false; }
    }

    public static bool SelfTest()
    {
        // Fixed test vector generated using standard AES-GCM; Android uses the same
        // big-endian header, 12-byte nonce, full header as AAD, and appended tag.
        byte[] key = Convert.FromHexString("000102030405060708090A0B0C0D0E0F");
        byte[] packet = Convert.FromHexString("434D303101020304050607080000000002" +
            "461B8D25E6705B1E1A99EB9FC69AA8D9");
        using var gcm = new AesGcm(key, TagLength);
        if (!TryDecode(gcm, packet, out var session, out var seq, out var type, out var pcm) ||
            session != 0x0102030405060708UL || seq != 0 || type != Stop || pcm.Length != 0) return false;
        packet[^1] ^= 1;
        if (TryDecode(gcm, packet, out _, out _, out _, out _)) return false;
        return EncodeKey(key) == "AAECAwQFBgcICQoLDA0ODw";
    }
}
