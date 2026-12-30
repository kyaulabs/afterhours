package net.kyaulabs.hexagens.client;

import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

final class CreatureMesh {
    private static final int RAW_FRAMES = 0x414e4731;
    private static final int DELTA_TRACKS = 0x414e4732;

    record Triangle(int color, int[] xyz, float[] uv) {
        void draw(float[] p, PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
            draw(p, pose, out, light, overlay, 0);
        }

        void draw(float[] p, PoseStack.Pose pose, VertexConsumer out, int light, int overlay, float fill) {
            int a=xyz[0], b=xyz[1], c=xyz[2];
            float bx=p[b]-p[a], by=p[b+1]-p[a+1], bz=p[b+2]-p[a+2];
            float cx=p[c]-p[a], cy=p[c+1]-p[a+1], cz=p[c+2]-p[a+2];
            float nx=by*cz-bz*cy, ny=bz*cx-bx*cz, nz=bx*cy-by*cx;
            float length=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
            if (length < .000001f) return;
            int tint = color;
            if (fill > 0) {
                // Model-space fill catches upward planes and stays quieter under the neck and wing.
                float gain = fill * (.70f + .30f * Math.max(0, ny / length));
                int red = Math.min(255, Math.round((color >> 16 & 255) * gain));
                int green = Math.min(255, Math.round((color >> 8 & 255) * gain));
                int blue = Math.min(255, Math.round((color & 255) * gain));
                tint = 0xff000000 | red << 16 | green << 8 | blue;
            }
            for (int i=0; i<4; i++) {
                int corner=Math.min(i,2), at=xyz[corner];
                out.addVertex(pose,p[at],p[at+1],p[at+2]).setColor(tint).setUv(uv[2*corner],uv[2*corner+1])
                        .setOverlay(overlay).setLight(light).setNormal(pose,nx/length,ny/length,nz/length);
            }
        }
    }

    record Mesh(List<List<Triangle>> groups, short[][] poses) {}
    static Mesh load(String name) {
        var asset = CreatureMesh.class.getResourceAsStream("/assets/hexagens/models/entity/"+name+".bin.gz");
        if (asset == null) throw new IllegalStateException("Missing creature mesh: "+name);
        try (var input = new DataInputStream(new BufferedInputStream(new GZIPInputStream(asset)))) {
            int format = input.readInt();
            if (format != RAW_FRAMES && format != DELTA_TRACKS)
                throw new IOException("Invalid creature mesh format for " + name);
            int vertices=input.readUnsignedShort(), triangles=input.readUnsignedShort(), frames=input.readUnsignedShort();
            int distinct = format == DELTA_TRACKS ? input.readUnsignedShort() : frames;
            if (vertices == 0 || distinct == 0 || distinct > frames)
                throw new IOException("Invalid creature animation dimensions for " + name);
            List<List<Triangle>> groups=List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
            for (int i=0; i<triangles; i++) {
                int group=input.readUnsignedByte();
                if (group >= groups.size()) throw new IOException("Invalid material group in " + name);
                int color=0xff000000 | input.readUnsignedByte()<<16 | input.readUnsignedByte()<<8 | input.readUnsignedByte();
                int[] xyz=new int[3];
                float[] uv=new float[6];
                for (int j=0; j<3; j++) {
                    xyz[j]=3*input.readUnsignedShort();
                    if (xyz[j] >= 3 * vertices) throw new IOException("Invalid vertex index in " + name);
                    uv[j*2]=input.readFloat();
                    uv[j*2+1]=input.readFloat();
                }
                groups.get(group).add(new Triangle(color,xyz,uv));
            }
            short[][] poses = new short[distinct][3 * vertices];
            if (format == DELTA_TRACKS) {
                poses = readTracks(input, poses, frames);
            } else {
                for (short[] frame : poses) for (int i=0; i<frame.length; i++) frame[i]=input.readShort();
            }
            if (input.read() != -1) throw new IOException("Trailing creature data for " + name);
            return new Mesh(groups, poses);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    // Duplicated clip frames can reference the same pose. Renderers interpolate into
    // their own buffers before applying the Wyrm's foot and neck corrections.
    private static short[][] readTracks(DataInputStream input, short[][] unique, int frameCount) throws IOException {
        short[][] poses = new short[frameCount][];
        for (int frame = 0; frame < frameCount; frame++) {
            int index = input.readUnsignedShort();
            if (index >= unique.length) throw new IOException("Invalid creature pose index");
            poses[frame] = unique[index];
        }
        for (int component = 0; component < unique[0].length; component++) {
            short value = 0;
            for (short[] pose : unique) {
                value += input.readShort();
                pose[component] = value;
            }
        }
        return poses;
    }
}
