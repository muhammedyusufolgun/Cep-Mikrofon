using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Diagnostics;
using NAudio.Wave;

namespace CepMikrofon.Alici;

internal sealed class LanReceiver : IDisposable
{
    private readonly Socket socket;
    private readonly Task worker;
    private readonly byte[] key;
    private readonly WaveOutEvent player;
    private readonly BufferedWaveProvider buffer;
    private volatile bool closing;
    private volatile bool disposed;
    public bool IsRunning => !worker.IsCompleted && !closing;
    public volatile string Status = "Bağlandı • telefon bekleniyor";
    public volatile int Level;
    private readonly HashSet<ulong> retired = new();
    private ulong? active;
    private int lastSequence = -1;
    private IPEndPoint? peer;
    private long lastPacket;
    private bool playing;

    public string Code { get; }

    public LanReceiver(IPAddress local, int device)
    {
        key = RandomNumberGenerator.GetBytes(16);
        Code = WireProtocol.EncodeKey(key);
        socket = new Socket(AddressFamily.InterNetwork, SocketType.Dgram, ProtocolType.Udp);
        player = new WaveOutEvent { DeviceNumber = device, DesiredLatency = 60, NumberOfBuffers = 3 };
        // Stereo duplication matches virtual cable endpoints. The original phone payload is mono 48 kHz PCM.
        buffer = new BufferedWaveProvider(new WaveFormat(48000, 16, 2)) {
            BufferDuration = TimeSpan.FromMilliseconds(100), DiscardOnBufferOverflow = true, ReadFully = true
        };
        try {
            socket.Bind(new IPEndPoint(local, WireProtocol.Port));
            socket.ReceiveTimeout = 40;
            socket.ReceiveBufferSize = 32768;
            player.Init(buffer);
            player.PlaybackStopped += (_, args) => {
                if (args.Exception != null && !closing) {
                    Status = "Ses çıkışı kesildi: " + args.Exception.Message;
                    closing = true;
                    socket.Close();
                }
            };
            worker = Task.Run(ReceiveLoop);
        } catch {
            socket.Dispose(); player.Dispose(); CryptographicOperations.ZeroMemory(key); throw;
        }
    }

    private void Silence()
    {
        if (playing) {
            player.Stop(); playing = false;
        }
        buffer.ClearBuffer(); Level = 0;
    }

    private void Retire()
    {
        if (active.HasValue) retired.Add(active.Value);
        active = null; peer = null; lastSequence = -1;
        Silence();
        Status = "Bağlandı • telefon bekleniyor";
    }

    private void ReceiveLoop()
    {
        var bytes = new byte[WireProtocol.HeaderLength + WireProtocol.FrameLength + WireProtocol.TagLength + 1];
        EndPoint source = new IPEndPoint(IPAddress.Any, 0);
        using var cipher = new AesGcm(key, WireProtocol.TagLength);
        try
        {
            while (!closing)
            {
                if (active.HasValue && Stopwatch.GetElapsedTime(lastPacket).TotalMilliseconds > 160) Retire();
                int length;
                try { length = socket.ReceiveFrom(bytes, ref source); }
                catch (SocketException ex) when (ex.SocketErrorCode == SocketError.TimedOut ||
                    ex.SocketErrorCode == SocketError.WouldBlock || ex.SocketErrorCode == SocketError.MessageSize) { continue; }
                if (closing) break;
                if (!WireProtocol.TryDecode(cipher, bytes.AsSpan(0, length), out var session, out var seq, out var type, out var audio)) continue;
                if (retired.Contains(session) || (active.HasValue && (session != active || seq <= lastSequence ||
                    !Equals(peer, source)))) continue;
                if (type == WireProtocol.Stop)
                {
                    if (active.HasValue) Retire();
                    else retired.Add(session);
                    continue;
                }
                if (!active.HasValue)
                {
                    active = session;
                    // ReceiveFrom replaces source; keep an independent endpoint.
                    var ep = (IPEndPoint)source;
                    peer = new IPEndPoint(ep.Address, ep.Port);
                }
                lastSequence = seq;
                lastPacket = Stopwatch.GetTimestamp();
                Status = "CANLI SES • " + peer!.Address;
                byte[] stereo = new byte[WireProtocol.FrameLength * 2];
                int peak = 0;
                for (int i = 0, j = 0; i < audio.Length; i += 2, j += 4)
                {
                    stereo[j] = stereo[j+2] = audio[i];
                    stereo[j+1] = stereo[j+3] = audio[i+1];
                    int sample = System.Buffers.Binary.BinaryPrimitives.ReadInt16LittleEndian(audio.AsSpan(i,2));
                    peak = Math.Max(peak, Math.Abs(sample));
                }
                Level = Math.Min(100, peak * 100 / 32768);
                // Drop accumulated audio if network or output stalls rather than introduce growing delay.
                if (buffer.BufferedDuration.TotalMilliseconds > 70) buffer.ClearBuffer();
                buffer.AddSamples(stereo, 0, stereo.Length);
                if (!playing) { player.Play(); playing = true; }
                // Cap session state safely: rotate pairing code by stopping rather than permitting replay.
                if (retired.Count >= 65536) {
                    Status = "Oturum sınırı • alıcıyı yeniden başlatın"; break;
                }
            }
        }
        catch (Exception ex) when (closing && (ex is SocketException || ex is ObjectDisposedException)) { }
        catch (Exception ex) { Status = "Alıcı hatası: " + ex.Message; }
        finally
        {
            try { Silence(); } catch { }
            try { player.Dispose(); } catch { }
            socket.Dispose();
            CryptographicOperations.ZeroMemory(key);
            disposed = true;
        }
    }

    public void Dispose()
    {
        if (disposed) return;
        closing = true;
        socket.Close();
        // No UI callbacks or blocking cross-thread calls occur in the receiver.
        try { worker.Wait(TimeSpan.FromSeconds(2)); } catch { }
    }
}
