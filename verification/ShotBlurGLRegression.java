import com.tacz.guns.compat.jyvr.ScopeWorldCopy;
import java.nio.file.*;
import org.lwjgl.opengl.GL;
import org.lwjgl.BufferUtils;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33.*;

/** Hidden desktop GL context: shader compilation, eye isolation, blur and capture state restoration. */
public class ShotBlurGLRegression {
    static int checks;
    static void check(boolean b,String message){checks++;if(!b)throw new AssertionError(message);}
    static int shader(int type,String text){int s=glCreateShader(type);glShaderSource(s,text);glCompileShader(s);check(glGetShaderi(s,GL_COMPILE_STATUS)==GL_TRUE,glGetShaderInfoLog(s));return s;}
    static int target(int size){
        int f=glGenFramebuffers(),t=glGenTextures();glBindTexture(GL_TEXTURE_2D,t);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,size,size,0,GL_RGBA,GL_UNSIGNED_BYTE,0L);
        glBindFramebuffer(GL_FRAMEBUFFER,f);glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,t,0);
        check(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE,"target complete");return f;
    }
    static void blur(int program,ScopeWorldCopy copy,int source,int destination,int size,float strength){
        glViewport(0,0,size,size);
        glUniform2f(glGetUniformLocation(program,"TexelSize"),1f/size,1f/size);
        glUniform1f(glGetUniformLocation(program,"Strength"),strength);
        for(int axis=0;axis<2;axis++){
            check(copy.capture(axis==0?source:destination,GL_COLOR_ATTACHMENT0,0,0,size,size),"capture each Gaussian axis");
            glBindFramebuffer(GL_FRAMEBUFFER,destination);glBindTexture(GL_TEXTURE_2D,copy.texture());
            glUniform2f(glGetUniformLocation(program,"Direction"),axis==0?1:0,axis==1?1:0);
            glDrawArrays(GL_TRIANGLES,0,3);
        }
    }
    public static void main(String[] args)throws Exception{
        check(glfwInit(),"GLFW initialization");glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,3);
        long window=glfwCreateWindow(64,64,"JYVR shader verification",0,0);check(window!=0,"hidden context");
        try{
            glfwMakeContextCurrent(window);GL.createCapabilities();System.out.println("OpenGL: "+glGetString(GL_RENDERER));
            Path path=Path.of(args[0]);int program=glCreateProgram();
            glAttachShader(program,shader(GL_VERTEX_SHADER,Files.readString(path.resolve("vr_shot_blur.vsh"))));
            glAttachShader(program,shader(GL_FRAGMENT_SHADER,Files.readString(path.resolve("vr_shot_blur.fsh"))));
            glLinkProgram(program);check(glGetProgrami(program,GL_LINK_STATUS)==GL_TRUE,glGetProgramInfoLog(program));
            glUseProgram(program);glUniform1i(glGetUniformLocation(program,"Sampler0"),0);
            glUniform2f(glGetUniformLocation(program,"TexelSize"),1f/64,1f/64);
            glBindVertexArray(glGenVertexArrays());glBindBuffer(GL_ARRAY_BUFFER,glGenBuffers());
            glBufferData(GL_ARRAY_BUFFER,new float[]{-1,-1,0,0,0, 3,-1,0,2,0, -1,3,0,0,2},GL_STATIC_DRAW);
            int pos=glGetAttribLocation(program,"Position"),uv=glGetAttribLocation(program,"UV0");
            glEnableVertexAttribArray(pos);glVertexAttribPointer(pos,3,GL_FLOAT,false,20,0);
            glEnableVertexAttribArray(uv);glVertexAttribPointer(uv,2,GL_FLOAT,false,20,12);
            int source=target(64),destination=target(64);var copy=new ScopeWorldCopy();
            glViewport(0,0,64,64);
            for(int eye=0;eye<2;eye++){
                glBindFramebuffer(GL_FRAMEBUFFER,source);glDisable(GL_SCISSOR_TEST);
                glClearColor(eye==0?1:0,0,eye==1?1:0,1);glClear(GL_COLOR_BUFFER_BIT);
                glEnable(GL_SCISSOR_TEST);glScissor(0,0,1,1);
                // The compositor may leave an unrelated framebuffer bound. Read the named final eye.
                glBindFramebuffer(GL_FRAMEBUFFER,destination);
                check(copy.capture(source,GL_COLOR_ATTACHMENT0,0,0,64,64),"capture eye");
                check(glIsEnabled(GL_SCISSOR_TEST)&&glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING)==destination,"capture restores state");
                glDisable(GL_SCISSOR_TEST);glBindFramebuffer(GL_FRAMEBUFFER,destination);glBindTexture(GL_TEXTURE_2D,copy.texture());
                blur(program,copy,source,destination,64,1);
                var pixels=BufferUtils.createByteBuffer(64*64*4);glReadPixels(0,0,64,64,GL_RGBA,GL_UNSIGNED_BYTE,pixels);
                for(int i=0;i<64*64;i++){check((pixels.get(i*4)&255)==(eye==0?255:0),"eye red isolation");check((pixels.get(i*4+2)&255)==(eye==1?255:0),"eye blue isolation");}
            }
            glBindFramebuffer(GL_FRAMEBUFFER,source);glClearColor(0,0,0,1);glClear(GL_COLOR_BUFFER_BIT);
            glEnable(GL_SCISSOR_TEST);glScissor(32,0,32,64);glClearColor(1,1,1,1);glClear(GL_COLOR_BUFFER_BIT);glDisable(GL_SCISSOR_TEST);
            check(copy.capture(source,GL_COLOR_ATTACHMENT0,0,0,64,64),"edge capture");
            glBindFramebuffer(GL_FRAMEBUFFER,destination);glBindTexture(GL_TEXTURE_2D,copy.texture());
            var pixel=BufferUtils.createByteBuffer(4);
            blur(program,copy,source,destination,64,0);glReadPixels(31,32,1,1,GL_RGBA,GL_UNSIGNED_BYTE,pixel);
            check((pixel.get(0)&255)==0,"zero strength preserves edge");
            blur(program,copy,source,destination,64,1);glReadPixels(31,32,1,1,GL_RGBA,GL_UNSIGNED_BYTE,pixel);
            check((pixel.get(0)&255)>0&&(pixel.get(0)&255)<255,"shot blends neighboring pixels");
            // A tiny projectile must remain one lobe, not spaced copies in a 3x3 pattern.
            for(int size:new int[]{64,1024}){
                int pointSource=target(size),pointDest=target(size),center=size/2;
                glBindFramebuffer(GL_FRAMEBUFFER,pointSource);glClearColor(0,0,0,1);glClear(GL_COLOR_BUFFER_BIT);
                glEnable(GL_SCISSOR_TEST);glScissor(center-1,center-1,3,3);glClearColor(1,1,1,1);glClear(GL_COLOR_BUFFER_BIT);glDisable(GL_SCISSOR_TEST);
                for(float strength:new float[]{0,.2f,1,2}){
                    blur(program,copy,pointSource,pointDest,size,strength);
                    var pixels=BufferUtils.createByteBuffer(49*49*4);glReadPixels(center-24,center-24,49,49,GL_RGBA,GL_UNSIGNED_BYTE,pixels);
                    int peak=pixels.get((24*49+24)*4)&255;check(peak>0,"point remains visible");
                    for(int axis=0;axis<2;axis++){
                        int previous=peak;
                        for(int distance=1;distance<=24;distance++){
                            int value=pixels.get(((axis==0?24:24+distance)*49+(axis==0?24+distance:24))*4)&255;
                            check(value<=previous+1,"no secondary projectile peaks at size="+size+" strength="+strength);
                            previous=value;
                        }
                    }
                }
            }
            check(glGetError()==GL_NO_ERROR,"no GL errors");copy.close();
            System.out.println("PASS ShotBlurGLRegression: "+checks+" assertions; shader link, eye isolation, edge blur and single-lobe projectile highlights");
        }finally{glfwDestroyWindow(window);glfwTerminate();}
    }
}
