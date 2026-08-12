package com.kbagent.agent;

import io.minio.*;
import io.minio.http.Method;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Component
public class ReportStorage {
    private final MinioClient client; private final String bucket; private final Duration expiry; private volatile boolean ready;
    public ReportStorage(MinioClient client,@Value("${kbagent.storage.report-bucket}")String bucket,
                         @Value("${kbagent.agent.download-expiry:10m}")Duration expiry){this.client=client;this.bucket=bucket;this.expiry=expiry;}
    public void upload(String key,InputStream stream,long size){try{ensure();client.putObject(PutObjectArgs.builder().bucket(bucket).object(key).stream(stream,size,-1)
            .contentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document").build());}catch(Exception e){throw new IllegalStateException("报告上传失败",e);}}
    public String presigned(String key){try{return client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder().method(Method.GET).bucket(bucket).object(key)
            .expiry(Math.toIntExact(expiry.toSeconds()), TimeUnit.SECONDS).build());}catch(Exception e){throw new IllegalStateException("下载地址生成失败",e);}}
    public Duration expiry(){return expiry;}
    public void delete(String key){try{client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build());}catch(Exception e){throw new IllegalStateException("报告清理失败",e);}}
    private synchronized void ensure()throws Exception{if(ready)return;if(!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build()))client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());ready=true;}
}
